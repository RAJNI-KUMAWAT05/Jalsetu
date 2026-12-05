package com.jalsetu.analytics;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class EnvironmentalAnalyticsDtos {
    private EnvironmentalAnalyticsDtos() {}

    public record Overview(long totalPollutionReports, long resolvedReports, long pendingReports,
                           long highSeverityReports, long waterbodiesWithRecordedActivity,
                           long verifiedCleanupContributions, long participatingCitizens,
                           long rewardCreditsIssued) {}

    public record PollutionTrend(String bucket, long reports, long resolved, long unresolved, long rejected) {}
    public record CleanupTrend(String bucket, long submitted, long verified) {}
    public record Trends(List<PollutionTrend> pollution, List<CleanupTrend> cleanup) {}
    public record Breakdown(Map<String, Long> counts) {}

    public record InspectionSnapshot(String code, String status, Instant inspectedAt, String findings) {}
    public record WaterQualitySnapshot(String sampleCode, Instant sampledAt, String samplingLocation,
                                       String provenance, boolean verified, boolean simulated, int measurementCount) {}
    public record WaterbodySummary(long id, String code, String name, String type, double latitude, double longitude,
                                   long pollutionReports, long unresolvedReports, long resolvedReports,
                                   InspectionSnapshot latestInspection, WaterQualitySnapshot latestWaterQuality) {}
    public record WaterbodyReport(long id, String reportCode, String category, String severity, String status,
                                  String location, Instant createdAt) {}
    public record WaterbodyInspection(long id, String inspectionCode, String status, Instant createdAt,
                                     Instant inspectionAt, String findings) {}
    public record WaterbodySample(String sampleCode, Instant sampledAt, String samplingLocation,
                                  String provenance, boolean verified, boolean simulated) {}
    public record WaterbodyDetail(WaterbodySummary waterbody, List<WaterbodyReport> reports,
                                  int reportPage, int reportSize, long reportTotalElements,
                                  List<WaterbodyInspection> inspections, List<WaterbodySample> samples) {}
    public record Page<T>(List<T> content, int page, int size, long totalElements, int totalPages) {}

    public record HotspotReport(long id, String reportCode, String category, String severity, String status,
                                String summary, String location, double latitude, double longitude,
                                String waterbodyName, Instant createdAt, long nearbyUnresolvedReports) {}
}
