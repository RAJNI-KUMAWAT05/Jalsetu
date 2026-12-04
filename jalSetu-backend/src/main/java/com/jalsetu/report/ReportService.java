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
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("reportCode")), pattern),
                        cb.like(cb.lower(root.get("locationText")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)));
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
        if (securityUtils.hasRole(RoleName.FIELD_OFFICER)
                && (report.getAssignedOfficer() == null
                || !report.getAssignedOfficer().getId().equals(currentUser.getId()))) {
            throw new ForbiddenException("You can only update reports assigned to you");
        }
        assertOfficerReportAccess(report);
        ReportStatus oldStatus = report.getStatus();
        ReportStatus newStatus = request.getStatus();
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
        if (securityUtils.hasRole(RoleName.FIELD_OFFICER)
                && (report.getAssignedOfficer() == null
                || !report.getAssignedOfficer().getId().equals(securityUtils.getCurrentPrincipal().getId()))) {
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
