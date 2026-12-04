package com.jalsetu.dashboard;

import com.jalsetu.common.ApiResponse;
import com.jalsetu.common.Enums.*;
import com.jalsetu.hotspot.HotspotRepository;
import com.jalsetu.inspection.CorrectiveActionRepository;
import com.jalsetu.inspection.InspectionRepository;
import com.jalsetu.report.PollutionReport;
import com.jalsetu.report.PollutionReportRepository;
import com.jalsetu.waterbody.WaterBodyRepository;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.auth.User;
import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.report.StatusHistoryRepository;
import com.jalsetu.cleanup.CleanupContributionRepository;
import com.jalsetu.cleanup.RewardTransactionRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Dashboard analytics. ALL values are calculated from actual database records.
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final WaterBodyRepository waterBodyRepository;
    private final PollutionReportRepository reportRepository;
    private final InspectionRepository inspectionRepository;
    private final CorrectiveActionRepository actionRepository;
    private final HotspotRepository hotspotRepository;
    private final UserRepository userRepository;
    private final StatusHistoryRepository statusHistoryRepository;
    private final SecurityUtils securityUtils;
    private final CleanupContributionRepository cleanupRepository;
    private final RewardTransactionRepository rewardRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> overview() {
        Map<String, Object> stats = new LinkedHashMap<>();

        stats.put("totalWaterBodies", waterBodyRepository.countByIsIllustrativeFalse());

        Map<ReportStatus, Long> reportStatusCounts = new EnumMap<>(ReportStatus.class);
        long totalReports = 0;
        for (Object[] row : reportRepository.countGroupedByStatus()) {
            ReportStatus status = (ReportStatus) row[0];
            long count = ((Number) row[1]).longValue();
            reportStatusCounts.put(status, count);
            totalReports += count;
        }
        stats.put("totalReports", totalReports);
        stats.put("pendingReports",
                reportStatusCounts.getOrDefault(ReportStatus.SUBMITTED, 0L)
                + reportStatusCounts.getOrDefault(ReportStatus.PENDING_REVIEW, 0L));
        stats.put("verifiedReports", reportStatusCounts.getOrDefault(ReportStatus.VERIFIED, 0L));
        stats.put("rejectedReports", reportStatusCounts.getOrDefault(ReportStatus.REJECTED, 0L));
        stats.put("resolvedReports", reportStatusCounts.getOrDefault(ReportStatus.RESOLVED, 0L));

        stats.put("pendingCleanupContributions", cleanupRepository.countByStatus("PENDING"));
        stats.put("approvedCleanupContributions", cleanupRepository.countByStatus("APPROVED"));
        stats.put("rejectedCleanupContributions", cleanupRepository.countByStatus("REJECTED"));
        stats.put("rewardCreditsAwarded", rewardRepository.sumAllCredits());

        stats.put("highPriorityHotspots", hotspotRepository.countByRiskCategoryAndIsIllustrativeFalse(RiskCategory.HIGH));

        Map<InspectionStatus, Long> inspCounts = new EnumMap<>(InspectionStatus.class);
        for (Object[] row : inspectionRepository.countGroupedByStatus()) {
            inspCounts.put((InspectionStatus) row[0], ((Number) row[1]).longValue());
        }
        stats.put("activeInspections",
                inspCounts.getOrDefault(InspectionStatus.ASSIGNED, 0L)
                + inspCounts.getOrDefault(InspectionStatus.IN_PROGRESS, 0L)
                + inspCounts.getOrDefault(InspectionStatus.READY_FOR_REVIEW, 0L)
                + inspCounts.getOrDefault(InspectionStatus.INFO_REQUESTED, 0L));
        stats.put("completedInspections", inspCounts.getOrDefault(InspectionStatus.COMPLETED, 0L)
                + inspCounts.getOrDefault(InspectionStatus.APPROVED, 0L) + inspCounts.getOrDefault(InspectionStatus.CLOSED, 0L));

        Map<ActionStatus, Long> actionCounts = new EnumMap<>(ActionStatus.class);
        for (Object[] row : actionRepository.countGroupedByStatus()) {
            actionCounts.put((ActionStatus) row[0], ((Number) row[1]).longValue());
        }
        stats.put("activeActions",
                actionCounts.getOrDefault(ActionStatus.PENDING, 0L)
                + actionCounts.getOrDefault(ActionStatus.IN_PROGRESS, 0L)
                + actionCounts.getOrDefault(ActionStatus.INFO_REQUESTED, 0L)
                + actionCounts.getOrDefault(ActionStatus.REJECTED, 0L));
        stats.put("completedActions",
                actionCounts.getOrDefault(ActionStatus.COMPLETED, 0L)
                + actionCounts.getOrDefault(ActionStatus.APPROVED, 0L));

        Map<String, Long> byCategory = new LinkedHashMap<>();
        for (PollutionCategory cat : PollutionCategory.values()) {
            byCategory.put(cat.name(), 0L);
        }
        for (Object[] row : reportRepository.countGroupedByCategory()) {
            byCategory.put(((PollutionCategory) row[0]).name(), ((Number) row[1]).longValue());
        }
        stats.put("reportsByCategory", byCategory);

        Map<String, Long> bySeverity = new LinkedHashMap<>();
        for (Severity severity : Severity.values()) bySeverity.put(severity.name(), 0L);
        for (Object[] row : reportRepository.countGroupedBySeverity()) bySeverity.put(((Severity) row[0]).name(), ((Number) row[1]).longValue());
        stats.put("reportsBySeverity", bySeverity);
        Map<String, Long> byWaterBody = new LinkedHashMap<>();
        for (Object[] row : reportRepository.countGroupedByWaterBody())
            byWaterBody.put((String) row[0], ((Number) row[1]).longValue());
        stats.put("reportsByWaterBody", byWaterBody);

        Instant now = Instant.now();
        List<InspectionStatus> openInspectionStatuses = List.of(InspectionStatus.ASSIGNED, InspectionStatus.IN_PROGRESS,
                InspectionStatus.INFO_REQUESTED, InspectionStatus.READY_FOR_REVIEW);
        List<ActionStatus> openActionStatuses = List.of(ActionStatus.PENDING, ActionStatus.IN_PROGRESS,
                ActionStatus.INFO_REQUESTED, ActionStatus.REJECTED);
        long totalInspections = inspCounts.values().stream().mapToLong(Long::longValue).sum();
        long closedInspections = inspCounts.getOrDefault(InspectionStatus.APPROVED, 0L)
                + inspCounts.getOrDefault(InspectionStatus.CLOSED, 0L)
                + inspCounts.getOrDefault(InspectionStatus.COMPLETED, 0L);
        long totalActions = actionCounts.values().stream().mapToLong(Long::longValue).sum();
        stats.put("overdueInspections", inspectionRepository.countByDeadlineBeforeAndStatusIn(now, openInspectionStatuses));
        stats.put("overdueActions", actionRepository.countByDueDateBeforeAndStatusIn(now, openActionStatuses));
        stats.put("inspectionCompletionRate", totalInspections == 0 ? 0 : Math.round(100.0 * closedInspections / totalInspections));
        stats.put("actionCompletionRate", totalActions == 0 ? 0 : Math.round(100.0 * actionCounts.getOrDefault(ActionStatus.APPROVED, 0L) / totalActions));
        stats.put("waterbodyRiskDistribution", hotspotRepository.findAllByOrderByPriorityScoreDesc().stream()
                .filter(h -> !Boolean.TRUE.equals(h.getIsIllustrative()))
                .collect(java.util.stream.Collectors.groupingBy(h -> h.getRiskCategory().name(),
                        java.util.stream.Collectors.counting())));
        stats.put("averageResolutionHours", averageResolutionHours());
        stats.put("officerWorkload", officerWorkload());

        stats.put("weeklyTrends", computeDailyTrends(7));

        List<Map<String, Object>> recent = reportRepository.findTop10ByOrderByCreatedAtDesc().stream()
                .map(this::reportSummary)
                .toList();
        stats.put("recentReports", recent);

        return ResponseEntity.ok(ApiResponse.ok(stats));
    }

    @GetMapping("/trends")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> trends(
            @RequestParam(defaultValue = "7") int days) {
        int clamped = Math.max(1, Math.min(days, 90));
        return ResponseEntity.ok(ApiResponse.ok(computeDailyTrends(clamped)));
    }

    @GetMapping("/kpis")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> kpis() {
        Map<ReportStatus, Long> reportStatusCounts = new EnumMap<>(ReportStatus.class);
        long totalReports = 0;
        for (Object[] row : reportRepository.countGroupedByStatus()) {
            long c = ((Number) row[1]).longValue();
            reportStatusCounts.put((ReportStatus) row[0], c);
            totalReports += c;
        }
        Map<InspectionStatus, Long> inspCounts = new EnumMap<>(InspectionStatus.class);
        for (Object[] row : inspectionRepository.countGroupedByStatus()) {
            inspCounts.put((InspectionStatus) row[0], ((Number) row[1]).longValue());
        }

        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("monitoredWaterBodies", String.format("%02d", waterBodyRepository.countByIsIllustrativeFalse()));
        kpis.put("pollutionReports", String.valueOf(totalReports));
        kpis.put("pendingVerification", String.valueOf(
                reportStatusCounts.getOrDefault(ReportStatus.SUBMITTED, 0L)
                + reportStatusCounts.getOrDefault(ReportStatus.PENDING_REVIEW, 0L)));
        kpis.put("priorityHotspots", String.format("%02d", hotspotRepository.countByRiskCategoryAndIsIllustrativeFalse(RiskCategory.HIGH)));
        kpis.put("activeInspections", String.format("%02d",
                inspCounts.getOrDefault(InspectionStatus.ASSIGNED, 0L)
                + inspCounts.getOrDefault(InspectionStatus.IN_PROGRESS, 0L)));
        kpis.put("issuesResolved", String.valueOf(reportStatusCounts.getOrDefault(ReportStatus.RESOLVED, 0L)));
        return ResponseEntity.ok(ApiResponse.ok(kpis));
    }

    @GetMapping("/citizen")
    @PreAuthorize("hasRole('CITIZEN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> citizenAnalytics() {
        List<PollutionReport> reports = reportRepository.findByReporterIdOrderByCreatedAtDesc(securityUtils.getCurrentPrincipal().getId());
        Map<String, Long> statuses = new LinkedHashMap<>();
        for (ReportStatus status : ReportStatus.values()) statuses.put(status.name(), 0L);
        reports.stream().filter(r -> !Boolean.TRUE.equals(r.getIsIllustrative()))
                .forEach(r -> statuses.compute(r.getStatus().name(), (k, v) -> v == null ? 1L : v + 1));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalReports", statuses.values().stream().mapToLong(Long::longValue).sum());
        data.put("resolvedReports", statuses.get(ReportStatus.RESOLVED.name()));
        data.put("reportsByStatus", statuses);
        data.put("recentReports", reports.stream().limit(10).map(this::reportSummary).toList());
        data.put("pendingCleanups", cleanupRepository.countByCitizenIdAndStatus(
                securityUtils.getCurrentPrincipal().getId(), "PENDING"));
        data.put("approvedCleanups", cleanupRepository.countByCitizenIdAndStatus(
                securityUtils.getCurrentPrincipal().getId(), "APPROVED"));
        data.put("rewardCredits", rewardRepository.sumCreditsByCitizenId(
                securityUtils.getCurrentPrincipal().getId()));
        return ResponseEntity.ok(ApiResponse.ok(data));
    }

    @GetMapping("/officer")
    @PreAuthorize("hasRole('FIELD_OFFICER')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> officerAnalytics() {
        Long officerId = securityUtils.getCurrentPrincipal().getId();
        Map<String, Long> inspectionCounts = new LinkedHashMap<>();
        for (InspectionStatus status : InspectionStatus.values()) inspectionCounts.put(status.name(), inspectionRepository.countByAssignedOfficerIdAndStatus(officerId, status));
        Map<String, Long> actionCounts = new LinkedHashMap<>();
        for (ActionStatus status : ActionStatus.values()) actionCounts.put(status.name(), actionRepository.countByAssignedOfficerIdAndStatus(officerId, status));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("inspectionsByStatus", inspectionCounts);
        data.put("actionsByStatus", actionCounts);
        data.put("assignedReports", reportRepository.count((root, query, cb) -> cb.and(
                cb.equal(root.get("assignedOfficer").get("id"), officerId),
                cb.isFalse(root.get("isIllustrative")))));
        data.put("pendingCleanupReviews", cleanupRepository.countByAssignedOfficerIdAndStatus(officerId, "PENDING"));
        data.put("completedInspections", inspectionRepository.countByAssignedOfficerIdAndStatus(officerId,
                InspectionStatus.APPROVED) + inspectionRepository.countByAssignedOfficerIdAndStatus(officerId,
                InspectionStatus.CLOSED) + inspectionRepository.countByAssignedOfficerIdAndStatus(officerId,
                InspectionStatus.COMPLETED));
        data.put("completedActions", actionRepository.countByAssignedOfficerIdAndStatus(officerId, ActionStatus.APPROVED)
                + actionRepository.countByAssignedOfficerIdAndStatus(officerId, ActionStatus.COMPLETED));
        data.put("overdueInspections", inspectionRepository.countByAssignedOfficerIdAndDeadlineBeforeAndStatusIn(officerId,
                Instant.now(), List.of(InspectionStatus.ASSIGNED, InspectionStatus.IN_PROGRESS, InspectionStatus.INFO_REQUESTED)));
        data.put("overdueActions", actionRepository.countByAssignedOfficerIdAndDueDateBeforeAndStatusIn(officerId,
                Instant.now(), List.of(ActionStatus.PENDING, ActionStatus.IN_PROGRESS, ActionStatus.INFO_REQUESTED, ActionStatus.REJECTED)));
        return ResponseEntity.ok(ApiResponse.ok(data));
    }

    private double averageResolutionHours() {
        List<com.jalsetu.report.StatusHistory> resolutions = statusHistoryRepository
                .findByEntityTypeAndToStatus(com.jalsetu.common.Enums.EntityType.REPORT, ReportStatus.RESOLVED.name());
        if (resolutions.isEmpty()) return 0;
        Map<Long, PollutionReport> reports = new HashMap<>();
        reportRepository.findAllById(resolutions.stream().map(com.jalsetu.report.StatusHistory::getEntityId).distinct().toList())
                .forEach(r -> reports.put(r.getId(), r));
        long totalHours = 0;
        long count = 0;
        for (com.jalsetu.report.StatusHistory h : resolutions) {
            PollutionReport r = reports.get(h.getEntityId());
            if (r != null && !Boolean.TRUE.equals(r.getIsIllustrative())) {
                totalHours += ChronoUnit.HOURS.between(r.getCreatedAt(), h.getCreatedAt());
                count++;
            }
        }
        return count == 0 ? 0 : Math.round((double) totalHours / count * 10.0) / 10.0;
    }

    private List<Map<String, Object>> officerWorkload() {
        Map<Long, Map<String, Long>> counts = new HashMap<>();
        for (Object[] row : inspectionRepository.workloadByOfficerAndStatus())
            counts.computeIfAbsent((Long) row[0], key -> new HashMap<>()).put("inspection_" + row[1], ((Number) row[2]).longValue());
        for (Object[] row : actionRepository.workloadByOfficerAndStatus())
            counts.computeIfAbsent((Long) row[0], key -> new HashMap<>()).put("action_" + row[1], ((Number) row[2]).longValue());
        List<Map<String, Object>> result = new ArrayList<>();
        for (User officer : userRepository.findByRoleNameAndActiveTrue(RoleName.FIELD_OFFICER)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("officerId", officer.getId()); row.put("officerName", officer.getFullName());
            row.putAll(counts.getOrDefault(officer.getId(), Map.of())); result.add(row);
        }
        return result;
    }

    private List<Map<String, Object>> computeDailyTrends(int days) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate startDay = today.minusDays(days - 1L);
        Instant since = startDay.atStartOfDay().toInstant(ZoneOffset.UTC);

        Map<LocalDate, Long> reportsPerDay = new HashMap<>();
        for (Instant ts : reportRepository.findCreatedAtSince(since)) {
            LocalDate day = ts.atZone(ZoneOffset.UTC).toLocalDate();
            reportsPerDay.merge(day, 1L, Long::sum);
        }

        Map<LocalDate, Long> inspectionsPerDay = new HashMap<>();
        for (Instant ts : inspectionRepository.findCreatedAtSince(since)) {
            LocalDate day = ts.atZone(ZoneOffset.UTC).toLocalDate();
            inspectionsPerDay.merge(day, 1L, Long::sum);
        }

        List<Map<String, Object>> series = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            LocalDate d = startDay.plusDays(i);
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("d", d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
            point.put("date", d.toString());
            point.put("reports", reportsPerDay.getOrDefault(d, 0L));
            point.put("inspections", inspectionsPerDay.getOrDefault(d, 0L));
            series.add(point);
        }
        return series;
    }

    private Map<String, Object> reportSummary(PollutionReport r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("reportCode", r.getReportCode());
        m.put("category", r.getCategory().name());
        m.put("status", r.getStatus().name());
        m.put("severity", r.getSeverity().name());
        m.put("createdAt", r.getCreatedAt());
        return m;
    }
}
