package com.jalsetu.inspection;

import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.BadRequestException;
import com.jalsetu.common.Enums.*;
import com.jalsetu.common.ForbiddenException;
import com.jalsetu.common.PageResponse;
import com.jalsetu.common.ResourceNotFoundException;
import com.jalsetu.inspection.InspectionDtos.*;
import com.jalsetu.notification.NotificationService;
import com.jalsetu.hotspot.HotspotScoringService;
import com.jalsetu.report.FileStorageService;
import com.jalsetu.report.PollutionReport;
import com.jalsetu.report.PollutionReportRepository;
import com.jalsetu.report.ReportDtos.ImageResponse;
import com.jalsetu.report.ReportImage;
import com.jalsetu.report.ReportImageRepository;
import com.jalsetu.report.StatusHistory;
import com.jalsetu.report.StatusHistoryRepository;
import com.jalsetu.waterbody.WaterBody;
import com.jalsetu.waterbody.WaterBodyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class InspectionService {

    private final InspectionRepository inspectionRepository;
    private final CorrectiveActionRepository actionRepository;
    private final PollutionReportRepository reportRepository;
    private final WaterBodyRepository waterBodyRepository;
    private final UserRepository userRepository;
    private final StatusHistoryRepository statusHistoryRepository;
    private final ReportImageRepository imageRepository;
    private final FileStorageService fileStorageService;
    private final SecurityUtils securityUtils;
    private final NotificationService notificationService;
    private final HotspotScoringService hotspotScoringService;

    // ---- Inspections ----

    @Transactional
    public InspectionResponse createInspection(CreateInspectionRequest req) {
        User creator = securityUtils.getCurrentUser();
        User officer = userRepository.findById(req.getAssignedOfficerId())
                .orElseThrow(() -> new ResourceNotFoundException("Officer not found"));
        if (officer.getRole().getName() != RoleName.FIELD_OFFICER || !Boolean.TRUE.equals(officer.getActive())) {
            throw new BadRequestException("Assigned user must be an active field officer");
        }

        PollutionReport report = null;
        if (req.getReportId() != null) {
            report = reportRepository.findById(req.getReportId())
                    .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
            if (report.getStatus() != ReportStatus.VERIFIED && report.getStatus() != ReportStatus.INSPECTION_ASSIGNED) {
                throw new BadRequestException("Inspections can only be assigned to verified or already assigned reports");
            }
        }
        WaterBody wb = null;
        if (req.getWaterBodyId() != null) {
            wb = waterBodyRepository.findById(req.getWaterBodyId())
                    .orElseThrow(() -> new ResourceNotFoundException("Water body not found"));
        } else if (report != null && report.getWaterBody() != null) {
            wb = report.getWaterBody();
        }
        validateCoordinatePair(req.getLatitude(), req.getLongitude());
        validateSchedule(req.getScheduledAt(), req.getDeadline());

        String code = "INSP-" + ThreadLocalRandom.current().nextInt(1000, 9999);

        Inspection insp = Inspection.builder()
                .inspectionCode(code)
                .report(report)
                .waterBody(wb)
                .assignedOfficer(officer)
                .createdBy(creator)
                .priority(req.getPriority() != null ? req.getPriority() : Priority.MEDIUM)
                .status(InspectionStatus.ASSIGNED)
                .deadline(req.getDeadline())
                .scheduledAt(req.getScheduledAt())
                .instructions(req.getInstructions())
                .latitude(req.getLatitude() != null ? req.getLatitude() : (wb != null ? wb.getLatitude() : null))
                .longitude(req.getLongitude() != null ? req.getLongitude() : (wb != null ? wb.getLongitude() : null))
                .build();

        insp = inspectionRepository.save(insp);

        if (report != null) {
            ReportStatus oldStatus = report.getStatus();
            User previousOfficer = report.getAssignedOfficer();
            report.setStatus(ReportStatus.INSPECTION_ASSIGNED);
            report.setAssignedOfficer(officer);
            reportRepository.save(report);
            if (oldStatus != ReportStatus.INSPECTION_ASSIGNED || previousOfficer == null
                    || !previousOfficer.getId().equals(officer.getId())) {
                String assignment = previousOfficer == null ? "assigned to " + officer.getFullName()
                        : "reassigned from " + previousOfficer.getFullName() + " to " + officer.getFullName();
                recordHistory(EntityType.REPORT, report.getId(), oldStatus.name(), ReportStatus.INSPECTION_ASSIGNED.name(), creator,
                        "Inspection " + code + " " + assignment);
                if (previousOfficer != null && !previousOfficer.getId().equals(officer.getId())) {
                    notificationService.notifyUser(previousOfficer, "Inspection reassigned",
                            code + " for " + report.getReportCode() + " was reassigned.",
                            NotificationType.INSPECTION_UPDATED, "INSPECTION", insp.getId());
                }
            }
        }

        recordHistory(EntityType.INSPECTION, insp.getId(), null, InspectionStatus.ASSIGNED.name(), creator, "Inspection created and assigned");

        notificationService.notifyUser(officer, "Inspection assigned",
                code + " assigned at " + (wb != null ? wb.getName() : "field location") + ".",
                NotificationType.INSPECTION_ASSIGNED, "INSPECTION", insp.getId());

        return InspectionResponse.from(insp);
    }

    @Transactional
    public InspectionResponse updateInspection(Long id, UpdateInspectionRequest req) {
        Inspection insp = inspectionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inspection not found"));

        User currentUser = securityUtils.getCurrentUser();
        boolean isOfficer = securityUtils.hasRole(RoleName.FIELD_OFFICER);
        if (isOfficer && !insp.getAssignedOfficer().getId().equals(currentUser.getId())) {
            throw new ForbiddenException("You can only update your own assigned inspections");
        }
        if (isOfficer && insp.getStatus() == InspectionStatus.COMPLETED
                && (req.getFindings() != null || req.getRecommendedAction() != null)) {
            throw new BadRequestException("Completed inspections cannot be edited");
        }

        if (isOfficer && (req.getAssignedOfficerId() != null || req.getPriority() != null
                || req.getScheduledAt() != null || req.getDeadline() != null || req.getInstructions() != null
                || req.getReviewNotes() != null)) {
            throw new ForbiddenException("Only administrators may change inspection assignment or schedule");
        }
        if (!isOfficer && (req.getObservedSeverity() != null || req.getAdditionalObservations() != null
                || req.getCorrectiveActionRequired() != null || req.getResolutionJustification() != null
                || req.getInspectionAt() != null)) {
            throw new ForbiddenException("Only the assigned field officer may submit field findings");
        }
        StringBuilder adminChangeAudit = new StringBuilder();

        if (!isOfficer && req.getAssignedOfficerId() != null
                && !req.getAssignedOfficerId().equals(insp.getAssignedOfficer().getId())) {
            if (insp.getStatus() == InspectionStatus.READY_FOR_REVIEW || insp.getStatus() == InspectionStatus.COMPLETED
                    || insp.getStatus() == InspectionStatus.APPROVED || insp.getStatus() == InspectionStatus.CLOSED) {
                throw new BadRequestException("An inspection cannot be reassigned after findings have been submitted for review");
            }
            User nextOfficer = activeFieldOfficer(req.getAssignedOfficerId());
            User previousOfficer = insp.getAssignedOfficer();
            insp.setAssignedOfficer(nextOfficer);
            adminChangeAudit.append("Reassigned to ").append(nextOfficer.getFullName()).append(". ");
            notificationService.notifyUser(nextOfficer, "Inspection assigned", insp.getInspectionCode() + " is assigned to you.",
                    NotificationType.INSPECTION_ASSIGNED, "INSPECTION", insp.getId());
            notificationService.notifyUser(previousOfficer, "Inspection reassigned", insp.getInspectionCode() + " was reassigned.",
                    NotificationType.INSPECTION_UPDATED, "INSPECTION", insp.getId());
            if (insp.getReport() != null) {
                PollutionReport linkedReport = insp.getReport();
                User reportPreviousOfficer = linkedReport.getAssignedOfficer();
                linkedReport.setAssignedOfficer(nextOfficer);
                reportRepository.save(linkedReport);
                recordHistory(EntityType.REPORT, linkedReport.getId(), linkedReport.getStatus().name(),
                        linkedReport.getStatus().name(), currentUser,
                        "Inspection " + insp.getInspectionCode() + " reassigned from "
                                + (reportPreviousOfficer == null ? "unassigned" : reportPreviousOfficer.getFullName())
                                + " to " + nextOfficer.getFullName());
                notificationService.notifyUser(linkedReport.getReporter(), "Field officer reassigned",
                        "A new field officer has been assigned to report " + linkedReport.getReportCode() + ".",
                        NotificationType.REPORT_STATUS_CHANGED, "REPORT", linkedReport.getId());
            }
        }
        if (req.getPriority() != null && !isOfficer && req.getPriority() != insp.getPriority()) {
            insp.setPriority(req.getPriority()); adminChangeAudit.append("Priority changed to ").append(req.getPriority()).append(". ");
        }
        if (req.getScheduledAt() != null && !isOfficer && !req.getScheduledAt().equals(insp.getScheduledAt())) {
            insp.setScheduledAt(req.getScheduledAt()); adminChangeAudit.append("Schedule changed. ");
        }
        if (req.getDeadline() != null && !isOfficer && !req.getDeadline().equals(insp.getDeadline())) {
            insp.setDeadline(req.getDeadline()); adminChangeAudit.append("Deadline changed. ");
        }
        if (req.getInstructions() != null && !isOfficer && !req.getInstructions().equals(insp.getInstructions())) {
            insp.setInstructions(req.getInstructions()); adminChangeAudit.append("Instructions updated. ");
        }
        if (!adminChangeAudit.isEmpty()) recordHistory(EntityType.INSPECTION, insp.getId(), insp.getStatus().name(),
                insp.getStatus().name(), currentUser, adminChangeAudit.toString().trim());
        validateSchedule(insp.getScheduledAt(), insp.getDeadline());

        boolean locationUpdated = false;
        if (req.getLatitude() != null || req.getLongitude() != null) {
            validateCoordinatePair(req.getLatitude(), req.getLongitude());
            locationUpdated = !Objects.equals(insp.getLatitude(), req.getLatitude())
                    || !Objects.equals(insp.getLongitude(), req.getLongitude());
            insp.setLatitude(req.getLatitude());
            insp.setLongitude(req.getLongitude());
        }
        if (locationUpdated) {
            recordHistory(EntityType.INSPECTION, insp.getId(), insp.getStatus().name(), insp.getStatus().name(), currentUser,
                    "Inspection site coordinates updated to " + req.getLatitude() + ", " + req.getLongitude());
            if (isOfficer) notificationService.notifyAdmins("Inspection location updated",
                    insp.getInspectionCode() + " site coordinates were updated by the assigned officer.",
                    NotificationType.INSPECTION_UPDATED, "INSPECTION", insp.getId());
            else notificationService.notifyUser(insp.getAssignedOfficer(), "Inspection location updated",
                    insp.getInspectionCode() + " site coordinates were updated by Authority.",
                    NotificationType.INSPECTION_UPDATED, "INSPECTION", insp.getId());
        }

        if (req.getFindings() != null) insp.setFindings(req.getFindings());
        if (req.getRecommendedAction() != null) insp.setRecommendedAction(req.getRecommendedAction());
        if (req.getAdditionalObservations() != null) insp.setAdditionalObservations(req.getAdditionalObservations());
        if (req.getObservedSeverity() != null) insp.setObservedSeverity(req.getObservedSeverity());
        if (req.getInspectionAt() != null) insp.setInspectionAt(req.getInspectionAt());
        if (req.getCorrectiveActionRequired() != null) insp.setCorrectiveActionRequired(req.getCorrectiveActionRequired());
        if (req.getResolutionJustification() != null) insp.setResolutionJustification(req.getResolutionJustification().trim());

        if (req.getStatus() != null) {
            String oldStatus = insp.getStatus().name();
            boolean validTransition = inspectionTransition(insp.getStatus(), req.getStatus(), isOfficer);
            if (!validTransition) {
                throw new BadRequestException("Invalid inspection status transition: "
                        + insp.getStatus() + " -> " + req.getStatus());
            }
            if ((req.getStatus() == InspectionStatus.READY_FOR_REVIEW || req.getStatus() == InspectionStatus.COMPLETED)
                    && (insp.getFindings() == null || insp.getFindings().isBlank())) {
                throw new BadRequestException("Inspection findings are required before submission");
            }
            if (isOfficer && (req.getStatus() == InspectionStatus.READY_FOR_REVIEW || req.getStatus() == InspectionStatus.COMPLETED)
                    && imageRepository.findByInspectionId(insp.getId()).isEmpty()) {
                throw new BadRequestException("Upload at least one inspection evidence file before submitting findings");
            }
            if (isOfficer && (req.getStatus() == InspectionStatus.READY_FOR_REVIEW || req.getStatus() == InspectionStatus.COMPLETED)
                    && (insp.getObservedSeverity() == null || insp.getCorrectiveActionRequired() == null)) {
                throw new BadRequestException("Observed severity and corrective-action decision are required before submission");
            }
            if (isOfficer && Boolean.FALSE.equals(insp.getCorrectiveActionRequired())
                    && (insp.getResolutionJustification() == null || insp.getResolutionJustification().isBlank())) {
                throw new BadRequestException("Explain why no corrective action is required before submission");
            }
            if (isOfficer && Boolean.TRUE.equals(insp.getCorrectiveActionRequired())
                    && (insp.getRecommendedAction() == null || insp.getRecommendedAction().isBlank())) {
                throw new BadRequestException("Describe the recommended corrective work before submission");
            }
            if (isOfficer && req.getStatus() == InspectionStatus.IN_PROGRESS && insp.getStartedAt() == null) {
                insp.setStartedAt(Instant.now());
                if (insp.getReport() != null && insp.getReport().getStatus() == ReportStatus.INSPECTION_ASSIGNED) {
                    PollutionReport linkedReport = insp.getReport();
                    ReportStatus oldReportStatus = linkedReport.getStatus();
                    linkedReport.setStatus(ReportStatus.ACTION_IN_PROGRESS);
                    linkedReport.setAssignedOfficer(insp.getAssignedOfficer());
                    reportRepository.save(linkedReport);
                    recordHistory(EntityType.REPORT, linkedReport.getId(), oldReportStatus.name(),
                            ReportStatus.ACTION_IN_PROGRESS.name(), currentUser,
                            "Inspection " + insp.getInspectionCode() + " started by assigned field officer");
                }
            }
            insp.setStatus(req.getStatus());
            if (req.getStatus() == InspectionStatus.COMPLETED || req.getStatus() == InspectionStatus.READY_FOR_REVIEW) {
                insp.setCompletedAt(Instant.now());
                insp.setFindingsSubmittedAt(Instant.now());
                if (insp.getInspectionAt() == null) insp.setInspectionAt(Instant.now());
            }
            if (req.getReviewNotes() != null) insp.setReviewNotes(req.getReviewNotes());
            if (req.getStatus() == InspectionStatus.INFO_REQUESTED) {
                if (req.getReviewNotes() == null || req.getReviewNotes().isBlank()) {
                    throw new BadRequestException("Review notes are required when requesting additional information");
                }
                insp.setReviewedBy(currentUser);
                notifyInspector(insp, "Additional inspection information requested",
                        req.getReviewNotes() != null ? req.getReviewNotes() : "Please update the inspection findings.");
            }
            if (req.getStatus() == InspectionStatus.IN_PROGRESS && isOfficer) {
                notificationService.notifyAdmins("Inspection started", insp.getInspectionCode()
                                + " was started by " + currentUser.getFullName() + ".",
                        NotificationType.INSPECTION_UPDATED, "INSPECTION", insp.getId());
            }
            if (req.getStatus() == InspectionStatus.APPROVED) {
                if (insp.getStartedAt() == null || insp.getFindingsSubmittedAt() == null) {
                    throw new BadRequestException("Inspection start and findings submission must be recorded before approval");
                }
                if (imageRepository.findByInspectionId(insp.getId()).isEmpty()) {
                    throw new BadRequestException("Inspection evidence is required before approval");
                }
                if (insp.getObservedSeverity() == null || insp.getCorrectiveActionRequired() == null) {
                    throw new BadRequestException("Observed severity and corrective-action decision are required before approval");
                }
                if (Boolean.TRUE.equals(insp.getCorrectiveActionRequired())
                        && (insp.getRecommendedAction() == null || insp.getRecommendedAction().isBlank())) {
                    throw new BadRequestException("Recommended corrective work must be recorded before approval");
                }
                if (Boolean.FALSE.equals(insp.getCorrectiveActionRequired())
                        && (insp.getResolutionJustification() == null || insp.getResolutionJustification().isBlank())) {
                    throw new BadRequestException("A reason is required when corrective action is not needed");
                }
                insp.setReviewedBy(currentUser);
                insp.setApprovedAt(Instant.now());
                notificationService.notifyAdmins("Inspection review completed", insp.getInspectionCode() + " was approved.",
                        NotificationType.INSPECTION_REVIEW, "INSPECTION", insp.getId());
                if (insp.getWaterBody() != null) hotspotScoringService.recalculateWaterBody(insp.getWaterBody().getId());
            }
            if (req.getStatus() == InspectionStatus.CLOSED) insp.setClosedAt(Instant.now());
            recordHistory(EntityType.INSPECTION, insp.getId(), oldStatus, req.getStatus().name(), currentUser, null);
            if (insp.getReport() != null && (req.getStatus() == InspectionStatus.READY_FOR_REVIEW
                    || req.getStatus() == InspectionStatus.COMPLETED || req.getStatus() == InspectionStatus.INFO_REQUESTED
                    || req.getStatus() == InspectionStatus.APPROVED)) {
                String publicEvent = switch (req.getStatus()) {
                    case READY_FOR_REVIEW, COMPLETED -> "Inspection findings submitted for Admin review";
                    case INFO_REQUESTED -> "Inspection returned for field changes: " + insp.getReviewNotes();
                    case APPROVED -> "Inspection findings approved by Admin";
                    default -> "Inspection updated";
                };
                recordHistory(EntityType.REPORT, insp.getReport().getId(), insp.getReport().getStatus().name(),
                        insp.getReport().getStatus().name(), currentUser, publicEvent);
            }
            notifyInspectionReporter(insp, "Inspection progress updated",
                    insp.getInspectionCode() + " is now " + req.getStatus().name().toLowerCase().replace('_', ' ') + ".");

            if (!(req.getStatus() == InspectionStatus.IN_PROGRESS && isOfficer)) {
                notificationService.notifyUser(insp.getCreatedBy(), "Inspection updated",
                        insp.getInspectionCode() + " status changed to " + req.getStatus().name(),
                        NotificationType.INSPECTION_UPDATED, "INSPECTION", insp.getId());
            }
            if (req.getStatus() == InspectionStatus.READY_FOR_REVIEW || req.getStatus() == InspectionStatus.COMPLETED) {
                notificationService.notifyAdmins("Inspection submitted for review", insp.getInspectionCode() + " findings are ready.",
                        NotificationType.INSPECTION_REVIEW, "INSPECTION", insp.getId());
            }
        }

        if (req.getStatus() == null && (req.getFindings() != null || req.getRecommendedAction() != null
                || req.getAdditionalObservations() != null || req.getObservedSeverity() != null
                || req.getCorrectiveActionRequired() != null || req.getResolutionJustification() != null
                || req.getInspectionAt() != null || locationUpdated)) {
            recordHistory(EntityType.INSPECTION, insp.getId(), insp.getStatus().name(), insp.getStatus().name(), currentUser,
                    "Inspection findings and field details saved");
        }

        insp = inspectionRepository.save(insp);
        return InspectionResponse.from(insp);
    }

    @Transactional(readOnly = true)
    public InspectionResponse getInspection(Long id) {
        Inspection insp = inspectionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inspection not found"));
        if (securityUtils.hasRole(RoleName.FIELD_OFFICER)) {
            if (!insp.getAssignedOfficer().getId().equals(securityUtils.getCurrentPrincipal().getId())) {
                throw new ForbiddenException("You can only view your own assigned inspections");
            }
        }
        return InspectionResponse.from(insp);
    }

    @Transactional(readOnly = true)
    public List<com.jalsetu.report.ReportDtos.StatusHistoryResponse> getInspectionHistory(Long id) {
        Inspection inspection = inspectionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inspection not found"));
        if (securityUtils.hasRole(RoleName.FIELD_OFFICER)
                && !inspection.getAssignedOfficer().getId().equals(securityUtils.getCurrentPrincipal().getId())) {
            throw new ForbiddenException("You can only view history for your own assigned inspections");
        }
        return statusHistoryRepository.findByEntityTypeAndEntityIdOrderByCreatedAtAsc(EntityType.INSPECTION, id)
                .stream().map(com.jalsetu.report.ReportDtos.StatusHistoryResponse::from).toList();
    }

    public PageResponse<InspectionResponse> listInspections(InspectionStatus status, Long reportId, Pageable pageable) {
        Long officerId = securityUtils.hasRole(RoleName.FIELD_OFFICER)
                ? securityUtils.getCurrentPrincipal().getId() : null;
        Page<InspectionResponse> page = inspectionRepository.searchInspections(officerId, status, reportId, pageable)
                .map(InspectionResponse::from);
        return PageResponse.from(page);
    }

    @Transactional
    public List<ImageResponse> uploadEvidence(Long inspectionId, List<MultipartFile> files) {
        if (files != null && files.size() > 5) throw new BadRequestException("Attach no more than five evidence files");
        Inspection insp = inspectionRepository.findById(inspectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Inspection not found"));
        User currentUser = securityUtils.getCurrentUser();
        if (securityUtils.hasRole(RoleName.FIELD_OFFICER)
                && !insp.getAssignedOfficer().getId().equals(currentUser.getId())) {
            throw new ForbiddenException("You can only upload evidence for your own assigned inspections");
        }
        List<ImageResponse> saved = new ArrayList<>();
        if (files != null) {
            for (MultipartFile file : files) {
                if (file != null && !file.isEmpty()) {
                    FileStorageService.StoredFile stored = fileStorageService.storeMedia(file);
                    ReportImage img = ReportImage.builder()
                            .inspection(insp)
                            .evidenceType(com.jalsetu.common.Enums.EvidenceType.INSPECTION)
                            .fileName(stored.fileName())
                            .originalFileName(stored.originalFileName())
                            .contentType(stored.contentType())
                            .fileSize(stored.fileSize())
                            .storagePath(stored.storagePath())
                            .uploadedBy(currentUser)
                            .build();
                    saved.add(ImageResponse.from(imageRepository.save(img)));
                }
            }
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ImageResponse> getEvidence(Long inspectionId) {
        Inspection insp = inspectionRepository.findById(inspectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Inspection not found"));
        if (securityUtils.hasRole(RoleName.FIELD_OFFICER)
                && !insp.getAssignedOfficer().getId().equals(securityUtils.getCurrentPrincipal().getId())) {
            throw new ForbiddenException("You can only view evidence for your own assigned inspections");
        }
        return imageRepository.findByInspectionId(inspectionId).stream()
                .map(ImageResponse::from)
                .toList();
    }

    @Transactional
    public List<ImageResponse> uploadActionEvidence(Long actionId, List<MultipartFile> files) {
        if (files != null && files.size() > 5) throw new BadRequestException("Attach no more than five evidence files");
        CorrectiveAction action = actionRepository.findById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Corrective action not found"));
        assertActionAccess(action);
        if (action.getStatus() == ActionStatus.APPROVED) throw new BadRequestException("Approved action evidence is read-only");
        User currentUser = securityUtils.getCurrentUser();
        List<ImageResponse> saved = new ArrayList<>();
        if (files != null) for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                FileStorageService.StoredFile stored = fileStorageService.storeMedia(file);
                ReportImage image = ReportImage.builder().correctiveAction(action)
                        .evidenceType(com.jalsetu.common.Enums.EvidenceType.CORRECTIVE_ACTION)
                        .fileName(stored.fileName()).originalFileName(stored.originalFileName())
                        .contentType(stored.contentType()).fileSize(stored.fileSize())
                        .storagePath(stored.storagePath()).uploadedBy(currentUser).build();
                saved.add(ImageResponse.from(imageRepository.save(image)));
            }
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ImageResponse> getActionEvidence(Long actionId) {
        CorrectiveAction action = actionRepository.findById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Corrective action not found"));
        assertActionAccess(action);
        return imageRepository.findByCorrectiveActionId(actionId).stream().map(ImageResponse::from).toList();
    }

    // ---- Corrective Actions ----

    @Transactional
    public ActionResponse createAction(CreateActionRequest req) {
        User creator = securityUtils.getCurrentUser();
        PollutionReport report = null;
        Inspection inspection = null;

        if (req.getReportId() != null) {
            report = reportRepository.findById(req.getReportId())
                    .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
        }
        if (req.getInspectionId() != null) {
            inspection = inspectionRepository.findById(req.getInspectionId())
                    .orElseThrow(() -> new ResourceNotFoundException("Inspection not found"));
        }
        if (report != null && inspection != null && inspection.getReport() != null
                && !inspection.getReport().getId().equals(report.getId())) {
            throw new BadRequestException("The selected report does not match the inspection");
        }
        if (inspection != null) {
            if (inspection.getReport() == null || (report != null && !inspection.getReport().getId().equals(report.getId()))) {
                throw new BadRequestException("A corrective action must be linked to the inspection's pollution report");
            }
            if (inspection.getStatus() != InspectionStatus.APPROVED && inspection.getStatus() != InspectionStatus.CLOSED) {
                throw new BadRequestException("Corrective action assignment is available after Admin approves the inspection");
            }
            if (!Boolean.TRUE.equals(inspection.getCorrectiveActionRequired())) {
                throw new BadRequestException("The approved inspection does not require corrective action");
            }
        }
        if (inspection != null && report == null) report = inspection.getReport();

        String code = "CA-" + ThreadLocalRandom.current().nextInt(1000, 9999);

        CorrectiveAction action = CorrectiveAction.builder()
                .actionCode(code)
                .report(report)
                .inspection(inspection)
                .createdBy(creator)
                .title(req.getTitle())
                .description(req.getDescription())
                .responsibleTeam(req.getResponsibleTeam())
                .priority(req.getPriority() != null ? req.getPriority() : Priority.MEDIUM)
                .status(ActionStatus.PENDING)
                .dueDate(req.getDueDate())
                .build();

        if (req.getAssignedOfficerId() != null) action.setAssignedOfficer(activeFieldOfficer(req.getAssignedOfficerId()));
        else if (inspection != null) action.setAssignedOfficer(activeFieldOfficer(inspection.getAssignedOfficer().getId()));
        else if (report != null && report.getAssignedOfficer() != null)
            action.setAssignedOfficer(activeFieldOfficer(report.getAssignedOfficer().getId()));
        if (action.getAssignedOfficer() == null) {
            throw new BadRequestException("Assign an active Field Officer to this corrective action");
        }

        action = actionRepository.save(action);
        recordHistory(EntityType.CORRECTIVE_ACTION, action.getId(), null, ActionStatus.PENDING.name(), creator, "Corrective action created");
        notificationService.notifyUser(action.getAssignedOfficer(), "Corrective action assigned",
                action.getActionCode() + " " + action.getTitle() + " was assigned to you.",
                NotificationType.ACTION_ASSIGNED, "CORRECTIVE_ACTION", action.getId());
        return ActionResponse.from(action);
    }

    @Transactional
    public ActionResponse updateAction(Long id, UpdateActionRequest req) {
        CorrectiveAction action = actionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Corrective action not found"));

        User currentUser = securityUtils.getCurrentUser();

        if (securityUtils.hasRole(RoleName.FIELD_OFFICER)) {
            if (action.getAssignedOfficer() == null || !action.getAssignedOfficer().getId().equals(currentUser.getId())) {
                throw new ForbiddenException("You can only update corrective actions assigned to you");
            }
        }
        StringBuilder actionAdminChangeAudit = new StringBuilder();

        if (req.getAssignedOfficerId() != null) {
            if (!securityUtils.hasRole(RoleName.ADMIN)) throw new ForbiddenException("Only administrators may assign actions");
            User previous = action.getAssignedOfficer();
            User next = activeFieldOfficer(req.getAssignedOfficerId());
            action.setAssignedOfficer(next);
            actionAdminChangeAudit.append("Reassigned to ").append(next.getFullName()).append(". ");
            if (previous != null && !previous.getId().equals(next.getId())) {
                notificationService.notifyUser(previous, "Corrective action reassigned", action.getActionCode() + " was reassigned.",
                        NotificationType.ACTION_REVIEW, "CORRECTIVE_ACTION", action.getId());
            }
            notificationService.notifyUser(next, "Corrective action assigned", action.getActionCode() + " was assigned to you.",
                    NotificationType.ACTION_ASSIGNED, "CORRECTIVE_ACTION", action.getId());
        }
        if (req.getDueDate() != null) {
            if (!securityUtils.hasRole(RoleName.ADMIN)) throw new ForbiddenException("Only administrators may change action deadlines");
            action.setDueDate(req.getDueDate());
            action.setExtensionRequestedDueDate(null);
            action.setExtensionRequestNotes(null);
            actionAdminChangeAudit.append("Deadline set or extended. ");
            notificationService.notifyUser(action.getAssignedOfficer(), "Action deadline updated",
                    action.getActionCode() + " deadline was updated by the authority.", NotificationType.ACTION_REVIEW,
                    "CORRECTIVE_ACTION", action.getId());
        }
        if (req.getExtensionRequestedDueDate() != null) {
            if (!securityUtils.hasRole(RoleName.FIELD_OFFICER)) throw new ForbiddenException("Deadline extension requests are for assigned officers");
            if (action.getDueDate() == null || !req.getExtensionRequestedDueDate().isAfter(action.getDueDate())) {
                throw new BadRequestException("Requested extension must be later than the current due date");
            }
            if (req.getExtensionRequestNotes() == null || req.getExtensionRequestNotes().isBlank()) {
                throw new BadRequestException("A reason is required for a deadline extension request");
            }
            action.setExtensionRequestedDueDate(req.getExtensionRequestedDueDate());
            action.setExtensionRequestNotes(req.getExtensionRequestNotes().trim());
            recordHistory(EntityType.CORRECTIVE_ACTION, action.getId(), action.getStatus().name(), action.getStatus().name(),
                    currentUser, "Deadline extension requested: " + req.getExtensionRequestNotes().trim());
            notificationService.notifyAdmins("Deadline extension requested", action.getActionCode() + " needs a deadline review.",
                    NotificationType.ACTION_REVIEW, "CORRECTIVE_ACTION", action.getId());
        }

        if (req.getWorkLocationConfirmed() != null) action.setWorkLocationConfirmed(req.getWorkLocationConfirmed());
        if (req.getStatus() != null) {
            ActionStatus oldStatus = action.getStatus();
            ActionStatus nextStatus = req.getStatus();
            if (nextStatus == ActionStatus.APPROVED && !securityUtils.hasRole(RoleName.ADMIN)) {
                throw new ForbiddenException("Only administrators can approve corrective action completion");
            }
            boolean validTransition = switch (oldStatus) {
                case PENDING -> nextStatus == ActionStatus.IN_PROGRESS;
                case IN_PROGRESS -> nextStatus == ActionStatus.COMPLETED;
                case COMPLETED -> nextStatus == ActionStatus.APPROVED
                        && securityUtils.hasRole(RoleName.ADMIN)
                        || nextStatus == ActionStatus.INFO_REQUESTED && securityUtils.hasRole(RoleName.ADMIN)
                        || nextStatus == ActionStatus.REJECTED && securityUtils.hasRole(RoleName.ADMIN);
                case INFO_REQUESTED, REJECTED -> nextStatus == ActionStatus.IN_PROGRESS;
                case APPROVED -> false;
            };
            if (!validTransition) {
                throw new BadRequestException("Invalid corrective action status transition: "
                        + oldStatus + " -> " + nextStatus);
            }
            if (nextStatus == ActionStatus.COMPLETED
                    && !securityUtils.hasRole(RoleName.FIELD_OFFICER)) {
                throw new ForbiddenException("Only the assigned field officer may submit action completion");
            }
            if (nextStatus == ActionStatus.IN_PROGRESS
                    && !securityUtils.hasRole(RoleName.FIELD_OFFICER)) {
                throw new ForbiddenException("Only the assigned field officer may start corrective action work");
            }
            if ((nextStatus == ActionStatus.INFO_REQUESTED || nextStatus == ActionStatus.REJECTED)
                    && !securityUtils.hasRole(RoleName.ADMIN)) {
                throw new ForbiddenException("Only administrators may review submitted action completion");
            }
            if (nextStatus == ActionStatus.APPROVED
                    && (req.getReviewNotes() == null || req.getReviewNotes().isBlank())) {
                throw new BadRequestException("Review notes are required to approve submitted action completion");
            }
            if ((nextStatus == ActionStatus.INFO_REQUESTED || nextStatus == ActionStatus.REJECTED)
                    && (req.getReviewNotes() == null || req.getReviewNotes().isBlank())) {
                throw new BadRequestException("Review notes are required for this decision");
            }
            if (nextStatus == ActionStatus.COMPLETED
                    && (req.getCompletionNotes() == null || req.getCompletionNotes().isBlank())
                    && (action.getCompletionNotes() == null || action.getCompletionNotes().isBlank())) {
                throw new BadRequestException("Completion notes are required before completing an action");
            }
            if (nextStatus == ActionStatus.COMPLETED && imageRepository.findByCorrectiveActionId(action.getId()).isEmpty()) {
                throw new BadRequestException("Upload corrective-action completion evidence before submitting this action");
            }
            if (nextStatus == ActionStatus.COMPLETED && !Boolean.TRUE.equals(action.getWorkLocationConfirmed())) {
                throw new BadRequestException("Confirm the corrective work location before submitting completion");
            }
        }

        if (req.getCompletionNotes() != null) action.setCompletionNotes(req.getCompletionNotes());
        if (req.getReviewNotes() != null) action.setReviewNotes(req.getReviewNotes());
        if (!actionAdminChangeAudit.isEmpty()) recordHistory(EntityType.CORRECTIVE_ACTION, action.getId(),
                action.getStatus().name(), action.getStatus().name(), currentUser, actionAdminChangeAudit.toString().trim());

        if (req.getStatus() != null) {
            String oldStatus = action.getStatus().name();
            action.setStatus(req.getStatus());
            if (req.getStatus() == ActionStatus.IN_PROGRESS && securityUtils.hasRole(RoleName.FIELD_OFFICER)
                    && action.getReport() != null
                    && action.getReport().getStatus() == ReportStatus.INSPECTION_ASSIGNED) {
                PollutionReport linkedReport = action.getReport();
                linkedReport.setStatus(ReportStatus.ACTION_IN_PROGRESS);
                reportRepository.save(linkedReport);
                recordHistory(EntityType.REPORT, linkedReport.getId(), ReportStatus.INSPECTION_ASSIGNED.name(),
                        ReportStatus.ACTION_IN_PROGRESS.name(), currentUser,
                        "Corrective action " + action.getActionCode() + " started");
            }
            if (req.getStatus() == ActionStatus.IN_PROGRESS && securityUtils.hasRole(RoleName.FIELD_OFFICER)
                    && action.getReport() != null) {
                notificationService.notifyAdmins("Corrective action started", action.getActionCode()
                                + " work started for report " + action.getReport().getReportCode() + ".",
                        NotificationType.ACTION_UPDATED, "CORRECTIVE_ACTION", action.getId());
                notificationService.notifyUser(action.getReport().getReporter(), "Corrective action started",
                        "Field work has started for corrective action " + action.getActionCode() + " on report "
                                + action.getReport().getReportCode() + ".",
                        NotificationType.ACTION_UPDATED, "CORRECTIVE_ACTION", action.getId());
            }
            if (req.getStatus() == ActionStatus.COMPLETED) {
                action.setCompletedAt(Instant.now());
            }
            if (req.getStatus() == ActionStatus.APPROVED) {
                action.setApprovedBy(currentUser);
                action.setApprovedAt(Instant.now());
                PollutionReport linkedReport = action.getReport();
                if (linkedReport != null) notificationService.notifyUser(linkedReport.getReporter(),
                        "Corrective action completed", "Work for " + linkedReport.getReportCode()
                                + " was approved and is awaiting final issue resolution review.",
                        NotificationType.ACTION_UPDATED, "REPORT", linkedReport.getId());
            }
            if (req.getStatus() == ActionStatus.INFO_REQUESTED || req.getStatus() == ActionStatus.REJECTED) {
                action.setReviewNotes(req.getReviewNotes());
                notificationService.notifyUser(action.getAssignedOfficer(), "Action review: " + req.getStatus().name(),
                        action.getActionCode() + ": " + (req.getReviewNotes() == null ? "Please review the authority feedback." : req.getReviewNotes()),
                        NotificationType.ACTION_REVIEW, "CORRECTIVE_ACTION", action.getId());
            }
            if (req.getStatus() == ActionStatus.COMPLETED) {
                notificationService.notifyAdmins("Action completion submitted", action.getActionCode() + " is ready for review.",
                        NotificationType.ACTION_REVIEW, "CORRECTIVE_ACTION", action.getId());
                if (action.getReport() != null) notificationService.notifyUser(action.getReport().getReporter(),
                        "Corrective work submitted for review", action.getActionCode() + " completion is awaiting Admin review.",
                        NotificationType.ACTION_UPDATED, "REPORT", action.getReport().getId());
            }
            if (req.getStatus() == ActionStatus.APPROVED) {
                notificationService.notifyUser(action.getAssignedOfficer(), "Action completion approved",
                        action.getActionCode() + " completion was approved.", NotificationType.ACTION_REVIEW,
                        "CORRECTIVE_ACTION", action.getId());
            }
            recordHistory(EntityType.CORRECTIVE_ACTION, action.getId(), oldStatus, req.getStatus().name(), currentUser, null);
            if (action.getReport() != null && (req.getStatus() == ActionStatus.IN_PROGRESS
                    || req.getStatus() == ActionStatus.COMPLETED || req.getStatus() == ActionStatus.APPROVED
                    || req.getStatus() == ActionStatus.INFO_REQUESTED || req.getStatus() == ActionStatus.REJECTED)) {
                String reportEvent = switch (req.getStatus()) {
                    case IN_PROGRESS -> "Corrective action work started: " + action.getActionCode();
                    case COMPLETED -> "Corrective action submitted for Admin review: " + action.getActionCode();
                    case APPROVED -> "Corrective action approved: " + action.getActionCode();
                    case INFO_REQUESTED, REJECTED -> "Corrective action returned for follow-up: " + action.getReviewNotes();
                    default -> "Corrective action updated";
                };
                recordHistory(EntityType.REPORT, action.getReport().getId(), action.getReport().getStatus().name(),
                        action.getReport().getStatus().name(), currentUser, reportEvent);
            }

            if (req.getStatus() != ActionStatus.IN_PROGRESS) notificationService.notifyAdmins("Corrective action updated",
                    action.getActionCode() + " status changed to " + req.getStatus().name(),
                    NotificationType.ACTION_UPDATED, "CORRECTIVE_ACTION", action.getId());
        }

        action = actionRepository.save(action);
        return ActionResponse.from(action);
    }

    @Transactional(readOnly = true)
    public ActionResponse getAction(Long id) {
        CorrectiveAction action = actionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Corrective action not found"));
        assertActionAccess(action);
        return ActionResponse.from(action);
    }

    @Transactional(readOnly = true)
    public PageResponse<ActionResponse> listActions(ActionStatus status, Long reportId, Pageable pageable) {
        Long officerId = securityUtils.hasRole(RoleName.FIELD_OFFICER)
                ? securityUtils.getCurrentPrincipal().getId() : null;
        Page<ActionResponse> page = actionRepository.searchActions(officerId, status, reportId, pageable)
                .map(ActionResponse::from);
        return PageResponse.from(page);
    }

    private void assertActionAccess(CorrectiveAction action) {
        if (!securityUtils.hasRole(RoleName.FIELD_OFFICER)) return;
        Long officerId = securityUtils.getCurrentPrincipal().getId();
        if (action.getAssignedOfficer() == null || !action.getAssignedOfficer().getId().equals(officerId)) {
            throw new ForbiddenException("You can only view corrective actions assigned to you");
        }
    }

    // ---- Helper ----
    private void recordHistory(EntityType type, Long entityId, String from, String to, User changedBy, String remarks) {
        statusHistoryRepository.save(StatusHistory.builder()
                .entityType(type)
                .entityId(entityId)
                .fromStatus(from)
                .toStatus(to)
                .changedBy(changedBy)
                .remarks(remarks)
                .createdAt(Instant.now())
                .build());
    }

    private void validateCoordinatePair(Double latitude, Double longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw new BadRequestException("Latitude and longitude must be provided together");
        }
        if (latitude != null && (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180)) {
            throw new BadRequestException("Coordinates are outside valid latitude/longitude ranges");
        }
    }

    private boolean inspectionTransition(InspectionStatus from, InspectionStatus to, boolean officer) {
        if (officer) return switch (from) {
            case ASSIGNED -> to == InspectionStatus.IN_PROGRESS;
            case INFO_REQUESTED -> to == InspectionStatus.IN_PROGRESS;
            case IN_PROGRESS -> to == InspectionStatus.READY_FOR_REVIEW || to == InspectionStatus.COMPLETED;
            default -> false;
        };
        return switch (from) {
            case ASSIGNED -> to == InspectionStatus.CANCELLED;
            case IN_PROGRESS -> to == InspectionStatus.CANCELLED;
            case READY_FOR_REVIEW, COMPLETED -> to == InspectionStatus.INFO_REQUESTED || to == InspectionStatus.APPROVED;
            case INFO_REQUESTED -> to == InspectionStatus.CANCELLED;
            case APPROVED -> to == InspectionStatus.CLOSED;
            case CLOSED, CANCELLED -> false;
        };
    }

    private User activeFieldOfficer(Long officerId) {
        User officer = userRepository.findById(officerId)
                .orElseThrow(() -> new ResourceNotFoundException("Officer not found"));
        if (officer.getRole().getName() != RoleName.FIELD_OFFICER || !Boolean.TRUE.equals(officer.getActive())) {
            throw new BadRequestException("Assigned user must be an active field officer");
        }
        return officer;
    }

    private void validateSchedule(Instant scheduledAt, Instant deadline) {
        if (scheduledAt != null && deadline != null && deadline.isBefore(scheduledAt)) {
            throw new BadRequestException("Deadline cannot be before the scheduled inspection time");
        }
    }

    private void notifyInspector(Inspection inspection, String title, String message) {
        notificationService.notifyUser(inspection.getAssignedOfficer(), title, message,
                NotificationType.INSPECTION_REVIEW, "INSPECTION", inspection.getId());
    }

    private void notifyInspectionReporter(Inspection inspection, String title, String message) {
        if (inspection.getReport() != null) {
            notificationService.notifyUser(inspection.getReport().getReporter(), title, message,
                    NotificationType.INSPECTION_UPDATED, "REPORT", inspection.getReport().getId());
        }
    }
}
