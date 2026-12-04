package com.jalsetu.hotspot;

import com.jalsetu.common.Enums.*;
import com.jalsetu.report.PollutionReport;
import com.jalsetu.report.PollutionReportRepository;
import com.jalsetu.waterbody.WaterBody;
import com.jalsetu.waterbody.WaterBodyRepository;
import com.jalsetu.waterquality.WaterQualityReadingRepository;
import com.jalsetu.notification.NotificationService;
import com.jalsetu.inspection.InspectionRepository;
import com.jalsetu.hotspot.HotspotDtos.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Explainable AI-assisted hotspot prioritization engine.
 * Uses a transparent weighted scoring algorithm (0-100 scale).
 * Architecture ready for future Python/scikit-learn integration.
 *
 * IMPORTANT: Calculated scores are triage signals to help prioritize inspections.
 * They do NOT prove actual pollution.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HotspotScoringService {

    private final PollutionReportRepository reportRepository;
    private final WaterBodyRepository waterBodyRepository;
    private final WaterQualityReadingRepository readingRepository;
    private final HotspotRepository hotspotRepository;
    private final NotificationService notificationService;
    private final InspectionRepository inspectionRepository;

    @Value("${app.hotspot.weights.report-count:0.25}")
    private double weightReportCount;
    @Value("${app.hotspot.weights.severity:0.20}")
    private double weightSeverity;
    @Value("${app.hotspot.weights.recurring:0.15}")
    private double weightRecurring;
    @Value("${app.hotspot.weights.waterbody-proximity:0.15}")
    private double weightProximity;
    @Value("${app.hotspot.weights.water-quality-evidence:0.10}")
    private double weightWaterQuality;
    @Value("${app.hotspot.weights.time-since-report:0.10}")
    private double weightTimeSince;
    @Value("${app.hotspot.weights.pending-status:0.05}")
    private double weightPending;

    /**
     * Recalculates all hotspot scores from current report data.
     */
    @Transactional
    public List<HotspotResponse> recalculateHotspots() {
        return recalculateHotspots(null);
    }

    @Transactional
    public List<HotspotResponse> recalculateWaterBody(Long waterBodyId) {
        return recalculateHotspots(Set.of(waterBodyId));
    }

    private List<HotspotResponse> recalculateHotspots(Set<Long> targetIds) {
        List<WaterBody> waterBodies = waterBodyRepository.findAll();
        Instant now = Instant.now();

        Map<Long, Long> reportCounts = new HashMap<>();
        reportRepository.countEligibleByWaterBody(ReportStatus.REJECTED)
                .forEach(row -> reportCounts.put((Long) row[0], ((Number) row[1]).longValue()));
        int maxReportsPerWB = reportCounts.values().stream().mapToInt(Long::intValue).max().orElse(1);

        List<Hotspot> updatedHotspots = new ArrayList<>();

        for (WaterBody wb : waterBodies) {
            if (targetIds != null && !targetIds.contains(wb.getId())) continue;
            if (Boolean.TRUE.equals(wb.getIsIllustrative())) continue;
            String hsCode = "HS-" + String.format("%02d", wb.getId());
            List<PollutionReport> wbReports = reportRepository.findByWaterBodyIdAndIsIllustrativeFalseAndStatusNot(
                    wb.getId(), ReportStatus.REJECTED);
            if (wbReports.isEmpty()) {
                hotspotRepository.findByHotspotCode(hsCode).ifPresent(hotspotRepository::delete);
                continue;
            }

            // --- Factor calculations ---
            List<String> factors = new ArrayList<>();

            // 1. Report count factor (0-100)
            double reportCountScore = Math.min(100.0, (reportCounts.getOrDefault(wb.getId(), 0L) * 100.0) / Math.max(maxReportsPerWB, 1));
            factors.add(String.format("Report count: %d reports (score: %.0f)", wbReports.size(), reportCountScore));

            // 2. Severity factor - weighted by severity level
            double severitySum = wbReports.stream().mapToDouble(r -> switch (r.getSeverity()) {
                case CRITICAL -> 100;
                case HIGH -> 80;
                case MEDIUM -> 50;
                case LOW -> 20;
            }).average().orElse(0);
            factors.add(String.format("Avg severity: %.0f", severitySum));

            // 3. Recurring: distinct categories reported
            long distinctCategories = wbReports.stream().map(PollutionReport::getCategory).distinct().count();
            double recurringScore = Math.min(100.0, distinctCategories * 25.0);
            factors.add(String.format("Distinct issue types: %d", distinctCategories));

            // Keep the existing proximity weight, while allowing approved inspection evidence
            // to add a bounded 0-10 point signal inside that existing component.
            long approvedFindings = inspectionRepository.countVerifiedFindingsByWaterBody(wb.getId(),
                    List.of(InspectionStatus.APPROVED, InspectionStatus.CLOSED));
            double proximityScore = Math.min(100.0, 90.0 + approvedFindings * 2.0);
            factors.add(String.format("Direct waterbody association; approved inspection findings: %d", approvedFindings));

            // 5. Water quality evidence
            long wqReadings = readingRepository.findByWaterBodyIdOrderBySampledAtAsc(wb.getId()).stream()
                    .filter(r -> Boolean.TRUE.equals(r.getIsVerified()) && !Boolean.TRUE.equals(r.getIsSimulated()))
                    .filter(r -> r.getMeasurements().stream().anyMatch(m -> m.getStatus() == ParameterStatus.MONITOR
                            || m.getStatus() == ParameterStatus.CRITICAL))
                    .count();
            double wqScore = wqReadings > 0 ? Math.min(100.0, wqReadings * 20.0) : 0;
            if (wqReadings > 0) {
                factors.add(String.format("Verified anomalous water-quality readings: %d", wqReadings));
            } else {
                factors.add("No confirmed water-quality anomaly data");
            }

            // 6. Time since most recent report (more recent = higher urgency)
            Instant latestReport = wbReports.stream()
                    .map(PollutionReport::getCreatedAt)
                    .max(Instant::compareTo)
                    .orElse(now);
            long hoursSince = Duration.between(latestReport, now).toHours();
            double timeSinceScore = hoursSince <= 24 ? 100 : hoursSince <= 72 ? 75 : hoursSince <= 168 ? 50 : 25;
            factors.add(String.format("Hours since last report: %d", hoursSince));

            // 7. Pending resolution status
            long pendingCount = wbReports.stream()
                    .filter(r -> r.getStatus() != ReportStatus.RESOLVED && r.getStatus() != ReportStatus.REJECTED)
                    .count();
            double pendingScore = Math.min(100.0, (pendingCount * 100.0) / Math.max(wbReports.size(), 1));
            factors.add(String.format("Pending reports: %d of %d", pendingCount, wbReports.size()));

            // --- Weighted composite score ---
            double compositeScore =
                    reportCountScore * weightReportCount +
                    severitySum * weightSeverity +
                    recurringScore * weightRecurring +
                    proximityScore * weightProximity +
                    wqScore * weightWaterQuality +
                    timeSinceScore * weightTimeSince +
                    pendingScore * weightPending;

            compositeScore = Math.max(0, Math.min(100, compositeScore));

            RiskCategory risk = compositeScore >= 65 ? RiskCategory.HIGH
                    : compositeScore >= 35 ? RiskCategory.MEDIUM
                    : RiskCategory.LOW;

            String suggestedAction = switch (risk) {
                case HIGH -> "Schedule priority field inspection within 24-48 hours.";
                case MEDIUM -> "Add to next inspection round. Monitor for escalation.";
                case LOW -> "Continue passive monitoring. Review if new reports arrive.";
            };

            // Find or create hotspot record
            Hotspot hotspot = hotspotRepository.findByHotspotCode(hsCode).orElse(
                    Hotspot.builder().hotspotCode(hsCode).build()
            );
            boolean wasHighRisk = hotspot.getId() != null && hotspot.getRiskCategory() == RiskCategory.HIGH;
            hotspot.setWaterBody(wb);
            hotspot.setName(wb.getName());
            hotspot.setLatitude(wb.getLatitude());
            hotspot.setLongitude(wb.getLongitude());
            hotspot.setPriorityScore(Math.round(compositeScore * 10.0) / 10.0);
            hotspot.setRiskCategory(risk);
            hotspot.setReportCount(wbReports.size());
            hotspot.setContributingFactors(String.join("; ", factors));
            hotspot.setSuggestedAction(suggestedAction);
            hotspot.setLastReportedAt(latestReport);
            hotspot.setIsIllustrative(false);
            hotspot.setCalculatedAt(now);

            updatedHotspots.add(hotspotRepository.save(hotspot));
            if (risk == RiskCategory.HIGH && !wasHighRisk) {
                notificationService.notifyAdmins("High-risk pollution hotspot", wb.getName() + " now has a high triage score.",
                        NotificationType.HOTSPOT_ALERT, "HOTSPOT", hotspot.getId());
            }
        }

        log.info("Recalculated {} hotspot scores", updatedHotspots.size());
        recalculateReportCoordinateHotspots(now);
        return hotspotRepository.findAllByOrderByPriorityScoreDesc().stream()
                .filter(h -> !Boolean.TRUE.equals(h.getIsIllustrative()))
                .map(HotspotResponse::from).toList();
    }

    /** Adds report-derived clusters at actual citizen report coordinates; old water-body hotspots remain intact. */
    private void recalculateReportCoordinateHotspots(Instant now) {
        List<PollutionReport> reports = reportRepository.findAll().stream()
                .filter(r -> !Boolean.TRUE.equals(r.getIsIllustrative()))
                .filter(r -> r.getStatus() != ReportStatus.REJECTED)
                .filter(r -> r.getLatitude() != null && r.getLongitude() != null)
                .toList();
        Map<String, List<PollutionReport>> clusters = new LinkedHashMap<>();
        for (PollutionReport report : reports) {
            int latCell = (int) Math.floor(report.getLatitude() * 100);
            int lngCell = (int) Math.floor(report.getLongitude() * 100);
            String code = String.format(java.util.Locale.ROOT, "RPT-%+04d-%+05d", latCell, lngCell);
            clusters.computeIfAbsent(code, ignored -> new ArrayList<>()).add(report);
        }
        Set<String> activeCodes = clusters.keySet();
        for (Hotspot old : hotspotRepository.findAll()) {
            if (old.getHotspotCode().startsWith("RPT-") && !activeCodes.contains(old.getHotspotCode())) {
                old.setIsIllustrative(true); // Retain historical record, hide stale report clusters.
                hotspotRepository.save(old);
            }
        }
        for (var entry : clusters.entrySet()) {
            List<PollutionReport> group = entry.getValue();
            double lat = group.stream().mapToDouble(PollutionReport::getLatitude).average().orElseThrow();
            double lng = group.stream().mapToDouble(PollutionReport::getLongitude).average().orElseThrow();
            double severity = group.stream().mapToDouble(r -> switch (r.getSeverity()) {
                case CRITICAL -> 100; case HIGH -> 80; case MEDIUM -> 50; case LOW -> 20;
            }).average().orElse(0);
            long pending = group.stream().filter(r -> r.getStatus() != ReportStatus.RESOLVED).count();
            double score = Math.min(100, Math.round((Math.min(100, group.size() * 25.0) * .4
                    + severity * .4 + (100.0 * pending / group.size()) * .2) * 10) / 10.0);
            RiskCategory risk = score >= 65 ? RiskCategory.HIGH : score >= 35 ? RiskCategory.MEDIUM : RiskCategory.LOW;
            Hotspot hotspot = hotspotRepository.findByHotspotCode(entry.getKey()).orElse(
                    Hotspot.builder().hotspotCode(entry.getKey()).build());
            hotspot.setWaterBody(null);
            hotspot.setName("Report cluster near " + String.format(java.util.Locale.ROOT, "%.4f, %.4f", lat, lng));
            hotspot.setLatitude(lat); hotspot.setLongitude(lng); hotspot.setPriorityScore(score);
            hotspot.setRiskCategory(risk); hotspot.setReportCount(group.size());
            hotspot.setContributingFactors(String.format(java.util.Locale.ROOT,
                    "%d database reports; average severity %.0f; %d unresolved", group.size(), severity, pending));
            hotspot.setSuggestedAction(risk == RiskCategory.HIGH
                    ? "Prioritize authority review and field verification."
                    : risk == RiskCategory.MEDIUM ? "Review in the next field inspection round."
                    : "Continue monitoring for additional reports.");
            hotspot.setLastReportedAt(group.stream().map(PollutionReport::getCreatedAt).max(Instant::compareTo).orElse(now));
            hotspot.setIsIllustrative(false); hotspot.setCalculatedAt(now);
            hotspotRepository.save(hotspot);
        }
    }

    @Transactional(readOnly = true)
    public List<HotspotResponse> getAllHotspots() {
        return hotspotRepository.findAllByOrderByPriorityScoreDesc()
                .stream()
                .filter(h -> !Boolean.TRUE.equals(h.getIsIllustrative()))
                .map(HotspotResponse::from)
                .toList();
    }

    public HotspotStats getStats() {
        return HotspotStats.builder()
                .totalHotspots(hotspotRepository.countByIsIllustrativeFalse())
                .highPriority(hotspotRepository.countByRiskCategoryAndIsIllustrativeFalse(RiskCategory.HIGH))
                .mediumPriority(hotspotRepository.countByRiskCategoryAndIsIllustrativeFalse(RiskCategory.MEDIUM))
                .lowPriority(hotspotRepository.countByRiskCategoryAndIsIllustrativeFalse(RiskCategory.LOW))
                .build();
    }
}
