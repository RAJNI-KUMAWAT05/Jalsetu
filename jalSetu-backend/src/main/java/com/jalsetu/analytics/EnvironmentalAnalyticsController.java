package com.jalsetu.analytics;

import com.jalsetu.common.ApiResponse;
import com.jalsetu.common.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

import static com.jalsetu.analytics.EnvironmentalAnalyticsDtos.*;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','FIELD_OFFICER')")
public class EnvironmentalAnalyticsController {
    private final EnvironmentalAnalyticsService analytics;

    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<Overview>> overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate) {
        validateDates(fromDate, toDate);
        return ResponseEntity.ok(ApiResponse.ok(analytics.overview(fromDate, toDate)));
    }

    @GetMapping("/pollution-trends")
    public ResponseEntity<ApiResponse<Trends>> trends(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate,
            @RequestParam(defaultValue = "day") String bucket) {
        validateDates(fromDate, toDate);
        return ResponseEntity.ok(ApiResponse.ok(analytics.trends(fromDate, toDate, bucket)));
    }

    @GetMapping("/severity-breakdown")
    public ResponseEntity<ApiResponse<Breakdown>> severity(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate) {
        validateDates(fromDate, toDate);
        return ResponseEntity.ok(ApiResponse.ok(analytics.severityBreakdown(fromDate, toDate)));
    }

    @GetMapping("/category-breakdown")
    public ResponseEntity<ApiResponse<Breakdown>> category(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate) {
        validateDates(fromDate, toDate);
        return ResponseEntity.ok(ApiResponse.ok(analytics.categoryBreakdown(fromDate, toDate)));
    }

    @GetMapping("/cleanup-impact")
    public ResponseEntity<ApiResponse<java.util.List<CleanupTrend>>> cleanup(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate,
            @RequestParam(defaultValue = "day") String bucket) {
        validateDates(fromDate, toDate);
        return ResponseEntity.ok(ApiResponse.ok(analytics.cleanupTrends(fromDate, toDate, bucket)));
    }

    @GetMapping("/waterbodies")
    public ResponseEntity<ApiResponse<Page<WaterbodySummary>>> waterbodies(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        validatePage(page, size, 100);
        return ResponseEntity.ok(ApiResponse.ok(analytics.waterbodies(search, page, size)));
    }

    @GetMapping("/waterbodies/{id}")
    public ResponseEntity<ApiResponse<WaterbodyDetail>> waterbodyDetail(@PathVariable long id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        validatePage(page, size, 100);
        return ResponseEntity.ok(ApiResponse.ok(analytics.waterbodyDetail(id, page, size)));
    }

    @GetMapping("/hotspots")
    public ResponseEntity<ApiResponse<Page<HotspotReport>>> hotspots(
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) Long waterbodyId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        validateDates(fromDate, toDate); validatePage(page, size, 500);
        if (severity != null && !java.util.Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL").contains(severity))
            throw new BadRequestException("Unsupported severity");
        return ResponseEntity.ok(ApiResponse.ok(analytics.hotspots(severity, waterbodyId, fromDate, toDate, page, size)));
    }

    private void validateDates(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) throw new BadRequestException("fromDate must be before toDate");
    }

    private void validatePage(int page, int size, int maxSize) {
        if (page < 0 || size < 1 || size > maxSize) throw new BadRequestException("Invalid pagination parameters");
    }
}
