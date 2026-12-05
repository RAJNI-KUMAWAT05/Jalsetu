package com.jalsetu.report;

import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.BadRequestException;
import com.jalsetu.common.Enums.*;
import com.jalsetu.common.ForbiddenException;
import com.jalsetu.common.PageResponse;
import com.jalsetu.common.ResourceNotFoundException;
import com.jalsetu.notification.NotificationService;
import com.jalsetu.hotspot.HotspotScoringService;
import com.jalsetu.inspection.CorrectiveAction;
import com.jalsetu.inspection.CorrectiveActionRepository;
import com.jalsetu.inspection.Inspection;
import com.jalsetu.inspection.InspectionRepository;
import com.jalsetu.common.ConflictException;
import com.jalsetu.report.ReportDtos.*;
import com.jalsetu.waterbody.WaterBody;
import com.jalsetu.waterbody.WaterBodyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {

    private final PollutionReportRepository reportRepository;
    private final ReportImageRepository imageRepository;
    private final StatusHistoryRepository statusHistoryRepository;
    private final WaterBodyRepository waterBodyRepository;
    private final UserRepository userRepository;
    private final SecurityUtils securityUtils;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;
    private final HotspotScoringService hotspotScoringService;
    private final InspectionRepository inspectionRepository;
    private final CorrectiveActionRepository actionRepository;

    @Transactional
    public ReportResponse createReport(CreateReportRequest request, List<MultipartFile> images) {
        User reporter = securityUtils.getCurrentUser();
        if (images != null && images.size() > 5) throw new BadRequestException("Attach no more than five evidence files");

        String reportCode = generateReportCode();

        WaterBody waterBody = null;
        if (request.getWaterBodyId() != null) {
            waterBody = waterBodyRepository.findById(request.getWaterBodyId())
                    .orElseThrow(() -> new ResourceNotFoundException("Water body not found"));
        }

        PollutionReport report = PollutionReport.builder()
                .reportCode(reportCode)
                .reporter(reporter)
                .waterBody(waterBody)
                .category(request.getCategory())
                .severity(request.getSeverity() != null ? request.getSeverity() : Severity.MEDIUM)
                .status(ReportStatus.SUBMITTED)
                .description(request.getDescription().trim())
                .locationText(request.getLocationText().trim())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .isIllustrative(false)
                .build();

        report = reportRepository.save(report);

        // Record initial status
        recordStatusChange(EntityType.REPORT, report.getId(), null, ReportStatus.SUBMITTED.name(), reporter, "Report submitted by citizen");

        // Handle images
        if (images != null && !images.isEmpty()) {
            for (MultipartFile file : images) {
                if (file != null && !file.isEmpty()) {
                    FileStorageService.StoredFile stored = fileStorageService.storeMedia(file);
                    ReportImage img = ReportImage.builder()
                            .report(report)
                            .fileName(stored.fileName())
                            .originalFileName(stored.originalFileName())
                            .contentType(stored.contentType())
                            .fileSize(stored.fileSize())
                            .storagePath(stored.storagePath())
                            .uploadedBy(reporter)
                            .build();
                    imageRepository.save(img);
                }
            }
        }

        // Notify admins
        notificationService.notifyAdmins(
                "New report submitted",
                reportCode + " reported near " + request.getLocationText() + " requires review.",
                NotificationType.REPORT_SUBMITTED, "REPORT", report.getId()
        );
        notificationService.notifyUser(reporter, "Report submitted", "Your report " + reportCode + " was submitted.",
                NotificationType.REPORT_SUBMITTED, "REPORT", report.getId());
        if (report.getSeverity() == Severity.CRITICAL) {
            notificationService.notifyAdmins("Critical pollution report", reportCode + " requires urgent authority review.",
                    NotificationType.REPORT_SUBMITTED, "REPORT", report.getId());
        }
        if (waterBody != null) hotspotScoringService.recalculateWaterBody(waterBody.getId());

        List<ReportImage> savedImages = imageRepository.findByReportId(report.getId());
        return ReportResponse.from(report, savedImages);
    }

    @Transactional(readOnly = true)
    public ReportResponse getReportByCode(String reportCode) {
        PollutionReport report = reportRepository.findByReportCode(reportCode)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found: " + reportCode));

        // Citizens can only view their own reports
        if (securityUtils.hasRole(RoleName.CITIZEN)) {
            if (!report.getReporter().getId().equals(securityUtils.getCurrentPrincipal().getId())) {
                throw new ForbiddenException("You can only view your own reports");
            }
        }
        assertOfficerReportAccess(report);

        List<ReportImage> imgs = imageRepository.findByReportId(report.getId());
        return ReportResponse.from(report, imgs);
    }

    @Transactional(readOnly = true)
    public ReportResponse getReportById(Long id) {
        PollutionReport report = reportRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));

        if (securityUtils.hasRole(RoleName.CITIZEN)) {
            if (!report.getReporter().getId().equals(securityUtils.getCurrentPrincipal().getId())) {
                throw new ForbiddenException("You can only view your own reports");
            }
        }
        assertOfficerReportAccess(report);

        List<ReportImage> imgs = imageRepository.findByReportId(report.getId());
        return ReportResponse.from(report, imgs);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportResponse> listReports(
            ReportStatus status, PollutionCategory category, Severity severity, Long waterBodyId,
            Instant fromDate, Instant toDate, String search, Pageable pageable) {
        boolean citizen = securityUtils.hasRole(RoleName.CITIZEN);
        Long reporterId = null;
        Long officerId = null;
        if (citizen) {
            reporterId = securityUtils.getCurrentPrincipal().getId();
        } else if (securityUtils.hasRole(RoleName.FIELD_OFFICER)) {
            officerId = securityUtils.getCurrentPrincipal().getId();
        }
        String cleanSearch = (search != null && !search.isBlank()) ? search.trim() : null;
        Long scopedReporterId = reporterId;
        Long scopedOfficerId = officerId;
        Specification<PollutionReport> filters = (root, query, cb) -> {
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                root.fetch("waterBody", jakarta.persistence.criteria.JoinType.LEFT);
                root.fetch("reporter", jakarta.persistence.criteria.JoinType.LEFT);
                root.fetch("assignedOfficer", jakarta.persistence.criteria.JoinType.LEFT);
            }
            List<jakarta.persistence.criteria.Predicate> predicates = new java.util.ArrayList<>();
            if (scopedReporterId != null) predicates.add(cb.equal(root.get("reporter").get("id"), scopedReporterId));
            if (scopedOfficerId != null) predicates.add(cb.equal(root.get("assignedOfficer").get("id"), scopedOfficerId));
            if (citizen) predicates.add(cb.isFalse(root.get("isIllustrative")));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (category != null) predicates.add(cb.equal(root.get("category"), category));
            if (severity != null) predicates.add(cb.equal(root.get("severity"), severity));
            if (waterBodyId != null) predicates.add(cb.equal(root.get("waterBody").get("id"), waterBodyId));
            if (fromDate != null) predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), fromDate));
            if (toDate != null) predicates.add(cb.lessThanOrEqualTo(root.<Instant>get("createdAt"), toDate));
            if (cleanSearch != null) {
                String pattern = "%" + cleanSearch.toLowerCase() + "%";
                List<jakarta.persistence.criteria.Predicate> searchPredicates = new ArrayList<>(List.of(
                        cb.like(cb.lower(root.get("reportCode")), pattern),
                        cb.like(cb.lower(root.get("locationText")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)));
                try {
                    searchPredicates.add(cb.equal(root.get("id"), Long.parseLong(cleanSearch)));
                } catch (NumberFormatException ignored) { /* Search text is not a numeric report ID. */ }
                predicates.add(cb.or(searchPredicates.toArray(jakarta.persistence.criteria.Predicate[]::new)));
            }
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        Page<ReportResponse> page = reportRepository.findAll(filters, pageable)
                .map(ReportResponse::from);
        return PageResponse.from(page);
    }

    @Transactional
    public ReportResponse updateReportStatus(Long reportId, UpdateReportStatusRequest request) {
        PollutionReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));

        User currentUser = securityUtils.getCurrentUser();
        assertOfficerReportAccess(report);
        ReportStatus oldStatus = report.getStatus();
        ReportStatus newStatus = request.getStatus();
        if (newStatus == ReportStatus.RESOLVED) {
            throw new BadRequestException("Use the resolution approval workflow to resolve a pollution issue");
        }
        boolean assignmentOnly = securityUtils.hasRole(RoleName.ADMIN)
                && oldStatus == ReportStatus.INSPECTION_ASSIGNED
                && newStatus == oldStatus
                && request.getAssignedOfficerId() != null;

        if (securityUtils.hasRole(RoleName.FIELD_OFFICER)
                && !(oldStatus == ReportStatus.INSPECTION_ASSIGNED
                && newStatus == ReportStatus.ACTION_IN_PROGRESS)) {
            throw new ForbiddenException("Field officers may only move their assigned reports into action");
        }

        if (!assignmentOnly) validateStatusTransition(oldStatus, newStatus);

        if (!assignmentOnly) report.setStatus(newStatus);

        if (newStatus == ReportStatus.REJECTED && request.getRejectionReason() != null) {
            report.setRejectionReason(request.getRejectionReason());
        }

        User previousOfficer = report.getAssignedOfficer();
        boolean assignmentChanged = false;
        if (newStatus == ReportStatus.INSPECTION_ASSIGNED && request.getAssignedOfficerId() != null) {
            User officer = userRepository.findById(request.getAssignedOfficerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Officer not found"));
            if (!officer.getRole().getName().equals(RoleName.FIELD_OFFICER) || !Boolean.TRUE.equals(officer.getActive())) {
                throw new BadRequestException("Assigned user must be an active field officer");
            }
            assignmentChanged = previousOfficer == null || !previousOfficer.getId().equals(officer.getId());
            report.setAssignedOfficer(officer);
            if (assignmentChanged) {
                notificationService.notifyUser(officer, previousOfficer == null ? "Inspection assigned" : "Report reassigned",
                        report.getReportCode() + " at " + report.getLocationText() + " assigned for inspection.",
                        NotificationType.INSPECTION_ASSIGNED, "REPORT", report.getId());
                if (previousOfficer != null) notificationService.notifyUser(previousOfficer, "Report reassigned",
                        report.getReportCode() + " was reassigned to another field officer.",
                        NotificationType.INSPECTION_UPDATED, "REPORT", report.getId());
            }
        }
        if (newStatus == ReportStatus.INSPECTION_ASSIGNED && request.getAssignedOfficerId() == null) {
            throw new BadRequestException("An active field officer must be assigned");
        }

        report = reportRepository.save(report);

        if (report.getWaterBody() != null
                && (newStatus == ReportStatus.VERIFIED || newStatus == ReportStatus.REJECTED || newStatus == ReportStatus.RESOLVED)) {
            hotspotScoringService.recalculateWaterBody(report.getWaterBody().getId());
        }

        if (assignmentChanged) {
            String assignmentNote = previousOfficer == null
                    ? "Assigned to " + report.getAssignedOfficer().getFullName()
                    : "Reassigned from " + previousOfficer.getFullName() + " to " + report.getAssignedOfficer().getFullName();
            String remarks = request.getRemarks() == null || request.getRemarks().isBlank()
                    ? assignmentNote : assignmentNote + ". " + request.getRemarks().trim();
            recordStatusChange(EntityType.REPORT, report.getId(), oldStatus.name(), newStatus.name(), currentUser, remarks);
        } else if (!assignmentOnly) {
            recordStatusChange(EntityType.REPORT, report.getId(), oldStatus.name(), newStatus.name(), currentUser, request.getRemarks());
        }

        // Notify reporter
        NotificationType notifType = assignmentOnly ? null : switch (newStatus) {
            case VERIFIED -> NotificationType.REPORT_VERIFIED;
            case REJECTED -> NotificationType.REPORT_REJECTED;
            case RESOLVED -> NotificationType.ISSUE_RESOLVED;
            default -> null;
        };
        if (notifType != null) {
            String msg = switch (newStatus) {
                case VERIFIED -> "Your report " + report.getReportCode() + " has been verified.";
                case REJECTED -> "Your report " + report.getReportCode() + " was not verified.";
                case RESOLVED -> "The issue in your report " + report.getReportCode() + " has been resolved.";
                default -> "";
            };
            notificationService.notifyUser(report.getReporter(), "Report " + newStatus.name().toLowerCase().replace('_', ' '),
                    msg, notifType, "REPORT", report.getId());
        }
        if (notifType == null && !assignmentOnly) {
            notificationService.notifyUser(report.getReporter(), "Report status: " + newStatus.name(),
                    "Your report " + report.getReportCode() + " is now " + newStatus.name().toLowerCase().replace('_', ' ') + ".",
                    NotificationType.REPORT_STATUS_CHANGED, "REPORT", report.getId());
        }
        if (!assignmentOnly && !securityUtils.hasRole(RoleName.ADMIN) && oldStatus != newStatus) {
            notificationService.notifyAdmins("Report status updated",
                    report.getReportCode() + " is now " + newStatus.name().toLowerCase().replace('_', ' ') + ".",
                    NotificationType.REPORT_STATUS_CHANGED, "REPORT", report.getId());
        }

        List<ReportImage> imgs = imageRepository.findByReportId(report.getId());
        return ReportResponse.from(report, imgs);
    }

    @Transactional
    public ReportResponse requestResolution(Long reportId, ResolutionRequest request) {
        if (!securityUtils.hasRole(RoleName.FIELD_OFFICER))
            throw new ForbiddenException("Only the assigned Field Officer may submit a resolution recommendation");
        PollutionReport report = reportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
        User officer = securityUtils.getCurrentUser();
        assertOfficerReportAccess(report);
        if (report.getStatus() != ReportStatus.ACTION_IN_PROGRESS)
            throw new ConflictException("The report must be in field work before requesting resolution");
        if (report.getResolvedAt() != null)
            throw new ConflictException("This issue has already been resolved");

        Inspection inspection = inspectionRepository.findFirstByReportIdOrderByCreatedAtDescIdDesc(reportId)
                .filter(i -> i.getAssignedOfficer() != null && i.getAssignedOfficer().getId().equals(officer.getId()))
                .orElseThrow(() -> new ForbiddenException("The latest inspection for this report is not assigned to you"));
        if (inspection.getFindings() == null || inspection.getFindings().isBlank())
            throw new BadRequestException("Save inspection findings before requesting issue resolution");
        if (inspection.getStatus() != com.jalsetu.common.Enums.InspectionStatus.APPROVED
                && inspection.getStatus() != com.jalsetu.common.Enums.InspectionStatus.CLOSED)
            throw new ConflictException("Inspection findings must be approved by Admin before requesting resolution");
        if ("REQUESTED".equals(report.getResolutionReviewStatus()))
            throw new ConflictException("A resolution request is already awaiting Admin review");
        if ("APPROVED".equals(report.getResolutionReviewStatus()) || report.getResolvedAt() != null)
            throw new ConflictException("This issue has already been resolved");
        if (imageRepository.findByInspectionId(inspection.getId()).isEmpty())
            throw new BadRequestException("Inspection evidence is required before requesting issue resolution");
        if (imageRepository.findByReportIdAndEvidenceType(reportId, EvidenceType.RESOLUTION).isEmpty())
            throw new BadRequestException("Upload at least one completion photo as resolution evidence before requesting review");

        List<CorrectiveAction> actions = actionRepository.findByReportIdOrderByCreatedAtAsc(reportId);
        if (Boolean.TRUE.equals(inspection.getCorrectiveActionRequired())) {
            if (actions.isEmpty()) throw new BadRequestException("A required corrective action has not been created");
            for (CorrectiveAction action : actions) {
                if (action.getStatus() != ActionStatus.APPROVED)
                    throw new ConflictException("All corrective actions must be completed and approved before issue resolution");
                if (imageRepository.findByCorrectiveActionId(action.getId()).isEmpty())
                    throw new BadRequestException("Approved corrective action is missing completion evidence");
            }
        } else if (inspection.getCorrectiveActionRequired() == null
                || inspection.getResolutionJustification() == null || inspection.getResolutionJustification().isBlank()) {
            throw new BadRequestException("Record whether corrective action is needed and provide a written justification");
        }

        report.setResolutionSummary(request.getResolutionSummary().trim());
        if (report.getAssignedOfficer() == null || !report.getAssignedOfficer().getId().equals(officer.getId())) {
            report.setAssignedOfficer(officer);
        }
        report.setResolutionRequestedAt(Instant.now());
        report.setResolutionRequestedBy(officer);
        report.setResolutionReviewStatus("REQUESTED");
        report.setResolutionReviewNotes(null);
        reportRepository.save(report);
        recordStatusChange(EntityType.REPORT, report.getId(), report.getStatus().name(), report.getStatus().name(), officer,
                "Resolution requested: " + request.getResolutionSummary().trim());
        notificationService.notifyAdmins("Issue resolution requested", report.getReportCode()
                        + " has been submitted for final resolution approval.",
                NotificationType.RESOLUTION_REQUESTED, "REPORT", report.getId());
        return ReportResponse.from(report, imageRepository.findByReportId(report.getId()));
    }

    @Transactional
    public List<ImageResponse> uploadResolutionEvidence(Long reportId, List<MultipartFile> files) {
        if (files == null || files.isEmpty() || files.size() > 5)
            throw new BadRequestException("Attach between one and five completion photos");
        PollutionReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
        User officer = securityUtils.getCurrentUser();
        assertOfficerReportAccess(report);
        if (report.getStatus() != ReportStatus.ACTION_IN_PROGRESS || report.getResolvedAt() != null)
            throw new ConflictException("Resolution evidence can only be uploaded for an active unresolved report");
        Inspection latestInspection = inspectionRepository.findFirstByReportIdOrderByCreatedAtDescIdDesc(reportId)
                .filter(i -> i.getAssignedOfficer() != null && i.getAssignedOfficer().getId().equals(officer.getId()))
                .orElseThrow(() -> new ForbiddenException("The latest inspection for this report is not assigned to you"));
        if (latestInspection.getStatus() != com.jalsetu.common.Enums.InspectionStatus.APPROVED
                && latestInspection.getStatus() != com.jalsetu.common.Enums.InspectionStatus.CLOSED) {
            throw new ConflictException("Inspection findings must be approved before uploading resolution evidence");
        }
        if ("REQUESTED".equals(report.getResolutionReviewStatus()) || "APPROVED".equals(report.getResolutionReviewStatus()))
            throw new ConflictException("Resolution evidence cannot be changed while review is pending or after approval");
        List<ReportImage> existing = imageRepository.findByReportIdAndEvidenceType(reportId, EvidenceType.RESOLUTION);
        int newUploads = 0;
        List<ImageResponse> saved = new ArrayList<>();
        for (MultipartFile file : files) {
            String sha256;
            try {
                sha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file.getBytes()));
            } catch (java.io.IOException | NoSuchAlgorithmException e) {
                throw new BadRequestException("Could not read completion evidence");
            }
            var duplicate = imageRepository.findByReportIdAndEvidenceTypeAndSha256(reportId, EvidenceType.RESOLUTION, sha256);
            if (duplicate.isPresent()) {
                saved.add(ImageResponse.from(duplicate.get()));
                continue;
            }
            if (existing.size() + newUploads >= 5) throw new BadRequestException("Attach no more than five completion photos");
            FileStorageService.StoredFile stored = fileStorageService.storeImage(file);
            ReportImage image = ReportImage.builder().report(report).evidenceType(EvidenceType.RESOLUTION)
                    .fileName(stored.fileName()).originalFileName(stored.originalFileName())
                    .contentType(stored.contentType()).fileSize(stored.fileSize()).storagePath(stored.storagePath())
                    .uploadedBy(officer).sha256(sha256).build();
            saved.add(ImageResponse.from(imageRepository.save(image)));
            newUploads++;
        }
        return saved;
    }

    @Transactional
    public ReportResponse approveResolution(Long reportId, ResolutionRequest request) {
        if (!securityUtils.hasRole(RoleName.ADMIN))
            throw new ForbiddenException("Only an administrator may approve final issue resolution");
        PollutionReport report = reportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
        if (report.getStatus() != ReportStatus.ACTION_IN_PROGRESS)
            throw new ConflictException("Only an active field-work report can be resolved");
        if (report.getResolvedAt() != null) throw new ConflictException("This issue has already been resolved");
        if (report.getResolutionRequestedAt() == null || report.getResolutionSummary() == null
                || report.getResolutionSummary().isBlank())
            throw new BadRequestException("The assigned Field Officer must submit a resolution recommendation first");
        if (!"REQUESTED".equals(report.getResolutionReviewStatus()))
            throw new ConflictException("There is no pending resolution request to approve");
        if (imageRepository.findByReportIdAndEvidenceType(reportId, EvidenceType.RESOLUTION).isEmpty())
            throw new BadRequestException("Resolution evidence is required before approval");

        Long requestingOfficerId = report.getResolutionRequestedBy() == null ? null : report.getResolutionRequestedBy().getId();
        Inspection inspection = inspectionRepository.findFirstByReportIdOrderByCreatedAtDescIdDesc(reportId)
                .filter(i -> i.getAssignedOfficer() != null && i.getAssignedOfficer().getId().equals(requestingOfficerId))
                .orElseThrow(() -> new BadRequestException("The resolution requester does not match the latest assigned inspection"));
        if (inspection.getStatus() != com.jalsetu.common.Enums.InspectionStatus.APPROVED
                && inspection.getStatus() != com.jalsetu.common.Enums.InspectionStatus.CLOSED)
            throw new ConflictException("Inspection findings must be approved before final resolution approval");
        if (Boolean.TRUE.equals(inspection.getCorrectiveActionRequired())) {
            List<CorrectiveAction> actions = actionRepository.findByReportIdOrderByCreatedAtAsc(reportId);
            if (actions.isEmpty() || actions.stream().anyMatch(a -> a.getStatus() != ActionStatus.APPROVED
                    || imageRepository.findByCorrectiveActionId(a.getId()).isEmpty()))
                throw new ConflictException("Required corrective actions and evidence are not fully approved");
        } else if (!Boolean.FALSE.equals(inspection.getCorrectiveActionRequired())
                || inspection.getResolutionJustification() == null || inspection.getResolutionJustification().isBlank()) {
            throw new BadRequestException("Inspection must record why corrective action was unnecessary");
        }
        if (imageRepository.findByInspectionId(inspection.getId()).isEmpty())
            throw new BadRequestException("Inspection evidence is required for final resolution");

        User admin = securityUtils.getCurrentUser();
        ReportStatus old = report.getStatus();
        report.setStatus(ReportStatus.RESOLVED);
        report.setResolutionSummary(request.getResolutionSummary().trim());
        report.setResolutionReviewStatus("APPROVED");
        report.setResolvedAt(Instant.now());
        report.setResolvedBy(admin);
        report = reportRepository.save(report);
        recordStatusChange(EntityType.REPORT, report.getId(), old.name(), ReportStatus.RESOLVED.name(), admin,
                "Issue resolution approved. " + report.getResolutionSummary());
        notificationService.notifyUser(report.getReporter(), "Issue resolved",
                "The issue in your report " + report.getReportCode() + " has been resolved. " + report.getResolutionSummary(),
                NotificationType.ISSUE_RESOLVED, "REPORT", report.getId());
        notificationService.notifyUser(report.getAssignedOfficer(), "Issue resolution approved",
                "Final resolution for " + report.getReportCode() + " was approved.",
                NotificationType.ISSUE_RESOLVED, "REPORT", report.getId());
        notificationService.notifyAdmins("Issue marked resolved", report.getReportCode() + " was resolved by "
                        + admin.getFullName() + ".",
                NotificationType.ISSUE_RESOLVED, "REPORT", report.getId());
        if (report.getWaterBody() != null) hotspotScoringService.recalculateWaterBody(report.getWaterBody().getId());
        return ReportResponse.from(report, imageRepository.findByReportId(report.getId()));
    }

    @Transactional
    public ReportResponse rejectResolution(Long reportId, ResolutionReviewRequest request) {
        if (!securityUtils.hasRole(RoleName.ADMIN))
            throw new ForbiddenException("Only an administrator may review issue resolution requests");
        PollutionReport report = reportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
        if (report.getStatus() != ReportStatus.ACTION_IN_PROGRESS || report.getResolvedAt() != null)
            throw new ConflictException("Only an active unresolved field-work report can be reviewed");
        if (!"REQUESTED".equals(report.getResolutionReviewStatus()))
            throw new ConflictException("There is no pending resolution request to return");
        report.setResolutionReviewStatus("REJECTED");
        report.setResolutionReviewNotes(request.getReviewNotes().trim());
        reportRepository.save(report);
        User admin = securityUtils.getCurrentUser();
        recordStatusChange(EntityType.REPORT, report.getId(), report.getStatus().name(), report.getStatus().name(), admin,
                "Resolution returned for follow-up: " + request.getReviewNotes().trim());
        notificationService.notifyUser(report.getAssignedOfficer(), "Resolution needs follow-up",
                "Admin returned the resolution request for " + report.getReportCode() + ": " + request.getReviewNotes().trim(),
                NotificationType.ACTION_REVIEW, "REPORT", report.getId());
        return ReportResponse.from(report, imageRepository.findByReportId(report.getId()));
    }

    @Transactional(readOnly = true)
    public List<StatusHistoryResponse> getReportHistory(Long reportId) {
        PollutionReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
        if (securityUtils.hasRole(RoleName.CITIZEN)
                && !report.getReporter().getId().equals(securityUtils.getCurrentPrincipal().getId())) {
            throw new ForbiddenException("You can only view history for your own reports");
        }
        assertOfficerReportAccess(report);
        return statusHistoryRepository.findByEntityTypeAndEntityIdOrderByCreatedAtAsc(EntityType.REPORT, reportId)
                .stream()
                .map(StatusHistoryResponse::from)
                .toList();
    }

    // ---- helpers ----

    private String generateReportCode() {
        int number = ThreadLocalRandom.current().nextInt(1000, 9999);
        String code = "JS-" + number;
        while (reportRepository.findByReportCode(code).isPresent()) {
            number = ThreadLocalRandom.current().nextInt(1000, 9999);
            code = "JS-" + number;
        }
        return code;
    }

    private void validateStatusTransition(ReportStatus from, ReportStatus to) {
        boolean valid = switch (from) {
            case SUBMITTED -> to == ReportStatus.PENDING_REVIEW;
            case PENDING_REVIEW -> to == ReportStatus.VERIFIED || to == ReportStatus.REJECTED;
            case VERIFIED -> to == ReportStatus.INSPECTION_ASSIGNED;
            case INSPECTION_ASSIGNED -> to == ReportStatus.ACTION_IN_PROGRESS;
            case ACTION_IN_PROGRESS -> to == ReportStatus.RESOLVED;
            default -> false;
        };
        if (!valid) {
            throw new BadRequestException("Invalid status transition: " + from + " → " + to);
        }
    }

    private void assertOfficerReportAccess(PollutionReport report) {
        if (!securityUtils.hasRole(RoleName.FIELD_OFFICER)) return;
        Long officerId = securityUtils.getCurrentPrincipal().getId();
        var latestInspection = report.getId() == null ? java.util.Optional.<Inspection>empty()
                : inspectionRepository.findFirstByReportIdOrderByCreatedAtDescIdDesc(report.getId());
        if (latestInspection.isPresent()) {
            if (latestInspection.get().getAssignedOfficer() == null
                    || !latestInspection.get().getAssignedOfficer().getId().equals(officerId)) {
                throw new ForbiddenException("You can only access reports assigned to you");
            }
            return;
        }
        if (report.getAssignedOfficer() == null || !report.getAssignedOfficer().getId().equals(officerId)) {
            throw new ForbiddenException("You can only access reports assigned to you");
        }
    }

    private void recordStatusChange(EntityType entityType, Long entityId, String from, String to, User changedBy, String remarks) {
        StatusHistory history = StatusHistory.builder()
                .entityType(entityType)
                .entityId(entityId)
                .fromStatus(from)
                .toStatus(to)
                .changedBy(changedBy)
                .remarks(remarks)
                .createdAt(Instant.now())
                .build();
        statusHistoryRepository.save(history);
    }
}
