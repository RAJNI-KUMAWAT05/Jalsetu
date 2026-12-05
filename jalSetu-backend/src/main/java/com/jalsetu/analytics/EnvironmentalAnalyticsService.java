package com.jalsetu.analytics;

import com.jalsetu.common.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.jalsetu.analytics.EnvironmentalAnalyticsDtos.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EnvironmentalAnalyticsService {
    private final NamedParameterJdbcTemplate jdbc;

    public Overview overview(Instant fromDate, Instant toDate) {
        MapSqlParameterSource params = dateParams(fromDate, toDate);
        String reportWhere = dateWhere("created_at", fromDate, toDate, params);
        String cleanupWhere = dateWhere("created_at", fromDate, toDate, params);
        String rewardWhere = dateWhere("created_at", fromDate, toDate, params);
        String waterbodyActivityWhere = " AND ("
                + "EXISTS (SELECT 1 FROM pollution_reports r WHERE r.water_body_id = wb.id AND r.is_illustrative = false"
                + dateWhere("r.created_at", fromDate, toDate, params) + ") OR "
                + "EXISTS (SELECT 1 FROM inspections i WHERE i.water_body_id = wb.id"
                + dateWhere("coalesce(i.inspection_at, i.created_at)", fromDate, toDate, params) + ") OR "
                + "EXISTS (SELECT 1 FROM water_quality_readings q WHERE q.water_body_id = wb.id"
                + dateWhere("q.sampled_at", fromDate, toDate, params) + "))";
        Map<String, Object> values = jdbc.queryForMap("""
                SELECT
                  (SELECT count(*) FROM pollution_reports WHERE is_illustrative = false """ + reportWhere + ") AS reports,\n"
                + "(SELECT count(*) FROM pollution_reports WHERE is_illustrative = false AND status = 'RESOLVED' " + reportWhere + ") AS resolved,\n"
                + "(SELECT count(*) FROM pollution_reports WHERE is_illustrative = false AND status IN ('SUBMITTED','PENDING_REVIEW') " + reportWhere + ") AS pending,\n"
                + "(SELECT count(*) FROM pollution_reports WHERE is_illustrative = false AND severity IN ('HIGH','CRITICAL') " + reportWhere + ") AS severe,\n"
                + "(SELECT count(DISTINCT wb.id) FROM water_bodies wb WHERE wb.is_illustrative = false " + waterbodyActivityWhere + ") AS monitored,\n"
                + "(SELECT count(*) FROM cleanup_contributions WHERE status = 'APPROVED' " + cleanupWhere + ") AS verified_cleanups,\n"
                + "(SELECT count(DISTINCT citizen_id) FROM cleanup_contributions WHERE status = 'APPROVED' " + cleanupWhere + ") AS citizens,\n"
                + "(SELECT coalesce(sum(credits), 0) FROM reward_transactions WHERE 1=1 " + rewardWhere + ") AS credits",
                params);
        return new Overview(number(values, "reports"), number(values, "resolved"), number(values, "pending"),
                number(values, "severe"), number(values, "monitored"), number(values, "verified_cleanups"),
                number(values, "citizens"), number(values, "credits"));
    }

    public Trends trends(Instant fromDate, Instant toDate, String bucket) {
        String unit = bucketUnit(bucket);
        MapSqlParameterSource params = dateParams(fromDate, toDate);
        String reportWhere = dateWhere("created_at", fromDate, toDate, params);
        List<PollutionTrend> pollution = jdbc.query("""
                SELECT date_trunc(:bucket, created_at) AS bucket,
                       count(*) AS reports,
                       count(*) FILTER (WHERE status = 'RESOLVED') AS resolved,
                       count(*) FILTER (WHERE status NOT IN ('RESOLVED','REJECTED')) AS unresolved,
                       count(*) FILTER (WHERE status = 'REJECTED') AS rejected
                FROM pollution_reports
                WHERE is_illustrative = false
                """ + reportWhere + " GROUP BY 1 ORDER BY 1",
                params.addValue("bucket", unit), (rs, row) -> new PollutionTrend(
                        rs.getTimestamp("bucket").toInstant().toString(), rs.getLong("reports"),
                        rs.getLong("resolved"), rs.getLong("unresolved"), rs.getLong("rejected")));

        return new Trends(pollution, cleanupTrends(fromDate, toDate, unit));
    }

    public List<CleanupTrend> cleanupTrends(Instant fromDate, Instant toDate, String bucket) {
        String unit = bucketUnit(bucket);
        MapSqlParameterSource cleanupParams = dateParams(fromDate, toDate);
        String cleanupWhere = dateWhere("created_at", fromDate, toDate, cleanupParams);
        return jdbc.query("""
                SELECT date_trunc(:bucket, created_at) AS bucket, count(*) AS submitted,
                       count(*) FILTER (WHERE status = 'APPROVED') AS verified
                FROM cleanup_contributions WHERE 1=1
                """ + cleanupWhere + " GROUP BY 1 ORDER BY 1",
                cleanupParams.addValue("bucket", unit), (rs, row) -> new CleanupTrend(
                        rs.getTimestamp("bucket").toInstant().toString(), rs.getLong("submitted"), rs.getLong("verified")));
    }

    public Breakdown severityBreakdown(Instant fromDate, Instant toDate) {
        return breakdown("severity", fromDate, toDate);
    }

    public Breakdown categoryBreakdown(Instant fromDate, Instant toDate) {
        return breakdown("category", fromDate, toDate);
    }

    private Breakdown breakdown(String column, Instant fromDate, Instant toDate) {
        if (!column.equals("severity") && !column.equals("category")) throw new IllegalArgumentException("Unsupported breakdown");
        MapSqlParameterSource params = dateParams(fromDate, toDate);
        String where = dateWhere("created_at", fromDate, toDate, params);
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("SELECT " + column + " AS label, count(*) AS total FROM pollution_reports WHERE is_illustrative = false "
                        + where + " GROUP BY " + column + " ORDER BY " + column,
                params, rs -> { counts.put(rs.getString("label"), rs.getLong("total")); });
        return new Breakdown(counts);
    }

    public Page<WaterbodySummary> waterbodies(String search, int page, int size) {
        int safePage = Math.max(0, page), safeSize = Math.min(100, Math.max(1, size));
        String normalized = search == null || search.isBlank() ? null : search.trim();
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("offset", (long) safePage * safeSize)
                .addValue("size", safeSize);
        String filter = " WHERE wb.is_illustrative = false AND ("
                + "EXISTS (SELECT 1 FROM pollution_reports r WHERE r.water_body_id = wb.id AND r.is_illustrative = false) "
                + "OR EXISTS (SELECT 1 FROM inspections i WHERE i.water_body_id = wb.id) "
                + "OR EXISTS (SELECT 1 FROM water_quality_readings q WHERE q.water_body_id = wb.id)) ";
        if (normalized != null) {
            filter += " AND (wb.name ILIKE :search OR wb.code ILIKE :search) ";
            params.addValue("search", "%" + normalized + "%");
        }
        long total = jdbc.queryForObject("SELECT count(*) FROM water_bodies wb" + filter, params, Long.class);
        List<WaterbodySummary> rows = jdbc.query(waterbodyQuery() + filter + " ORDER BY wb.name LIMIT :size OFFSET :offset",
                params, this::waterbodySummary);
        return new Page<>(rows, safePage, safeSize, total, (int) Math.ceil(total / (double) safeSize));
    }

    public WaterbodyDetail waterbodyDetail(long id, int requestedPage, int requestedSize) {
        int page = Math.max(0, requestedPage), size = Math.min(100, Math.max(1, requestedSize));
        MapSqlParameterSource params = new MapSqlParameterSource("id", id);
        List<WaterbodySummary> summaries = jdbc.query(waterbodyQuery() + " WHERE wb.is_illustrative = false AND wb.id = :id",
                params, this::waterbodySummary);
        if (summaries.isEmpty()) throw new ResourceNotFoundException("Waterbody not found");
        long reportTotal = jdbc.queryForObject("SELECT count(*) FROM pollution_reports WHERE water_body_id = :id AND is_illustrative = false", params, Long.class);
        MapSqlParameterSource reportParams = new MapSqlParameterSource("id", id)
                .addValue("limit", size).addValue("offset", (long) page * size);
        List<WaterbodyReport> reports = jdbc.query("""
                SELECT id, report_code, category, severity, status, location_text, created_at
                FROM pollution_reports WHERE water_body_id = :id AND is_illustrative = false
                ORDER BY created_at DESC LIMIT :limit OFFSET :offset
                """, reportParams, (rs, row) -> new WaterbodyReport(rs.getLong("id"), rs.getString("report_code"),
                rs.getString("category"), rs.getString("severity"), rs.getString("status"),
                rs.getString("location_text"), instant(rs, "created_at")));
        List<WaterbodyInspection> inspections = jdbc.query("""
                SELECT id, inspection_code, status, created_at, inspection_at, findings FROM inspections
                WHERE water_body_id = :id ORDER BY created_at DESC LIMIT 20
                """, params, (rs, row) -> new WaterbodyInspection(rs.getLong("id"), rs.getString("inspection_code"),
                rs.getString("status"), instant(rs, "created_at"), instant(rs, "inspection_at"), rs.getString("findings")));
        List<WaterbodySample> samples = jdbc.query("""
                SELECT sample_code, sampled_at, sampling_location, provenance, is_verified, is_simulated
                FROM water_quality_readings WHERE water_body_id = :id ORDER BY sampled_at DESC LIMIT 20
                """, params, (rs, row) -> new WaterbodySample(rs.getString("sample_code"), instant(rs, "sampled_at"),
                rs.getString("sampling_location"), rs.getString("provenance"), rs.getBoolean("is_verified"), rs.getBoolean("is_simulated")));
        return new WaterbodyDetail(summaries.getFirst(), reports, page, size, reportTotal, inspections, samples);
    }

    public Page<HotspotReport> hotspots(String severity, Long waterbodyId, Instant fromDate, Instant toDate,
                                        int requestedPage, int requestedSize) {
        int page = Math.max(0, requestedPage), size = Math.min(500, Math.max(1, requestedSize));
        MapSqlParameterSource params = dateParams(fromDate, toDate).addValue("size", size)
                .addValue("offset", (long) page * size);
        String filter = " AND r.status NOT IN ('RESOLVED','REJECTED') AND r.latitude IS NOT NULL AND r.longitude IS NOT NULL "
                + "AND r.latitude BETWEEN -85 AND 85 AND r.longitude BETWEEN -180 AND 180 ";
        if (severity != null && !severity.isBlank()) { filter += " AND r.severity = :severity "; params.addValue("severity", severity); }
        if (waterbodyId != null) { filter += " AND r.water_body_id = :waterbodyId "; params.addValue("waterbodyId", waterbodyId); }
        filter += dateWhere("r.created_at", fromDate, toDate, params);
        String base = " FROM pollution_reports r LEFT JOIN water_bodies wb ON wb.id = r.water_body_id "
                + "WHERE r.is_illustrative = false " + filter;
        long total = jdbc.queryForObject("SELECT count(*)" + base, params, Long.class);
        String sql = """
                WITH unresolved AS (
                  SELECT r.id, r.report_code, r.category, r.severity, r.status, r.description, r.location_text,
                         r.latitude, r.longitude, r.created_at, wb.name AS waterbody_name,
                         ST_ClusterDBSCAN(ST_Transform(ST_SetSRID(ST_MakePoint(r.longitude, r.latitude),4326),3857),
                                          eps := 500, minpoints := 2) OVER () AS cluster_id
                """ + base + """
                ), clustered AS (
                  SELECT *, count(*) OVER (PARTITION BY coalesce(cluster_id::text, 'single:' || id::text)) AS nearby_count
                  FROM unresolved
                )
                SELECT * FROM clustered ORDER BY nearby_count DESC, created_at DESC LIMIT :size OFFSET :offset
                """;
        List<HotspotReport> rows = jdbc.query(sql, params, (rs, row) -> new HotspotReport(rs.getLong("id"),
                rs.getString("report_code"), rs.getString("category"), rs.getString("severity"), rs.getString("status"),
                rs.getString("description"), rs.getString("location_text"), rs.getDouble("latitude"), rs.getDouble("longitude"),
                rs.getString("waterbody_name"), instant(rs, "created_at"), rs.getLong("nearby_count")));
        return new Page<>(rows, page, size, total, (int) Math.ceil(total / (double) size));
    }

    private String waterbodyQuery() {
        return """
                SELECT wb.id, wb.code, wb.name, wb.type, wb.latitude, wb.longitude,
                  (SELECT count(*) FROM pollution_reports r WHERE r.water_body_id = wb.id AND r.is_illustrative = false) AS report_count,
                  (SELECT count(*) FROM pollution_reports r WHERE r.water_body_id = wb.id AND r.is_illustrative = false AND r.status NOT IN ('RESOLVED','REJECTED')) AS unresolved_count,
                  (SELECT count(*) FROM pollution_reports r WHERE r.water_body_id = wb.id AND r.is_illustrative = false AND r.status = 'RESOLVED') AS resolved_count,
                  (SELECT i.inspection_code FROM inspections i WHERE i.water_body_id = wb.id ORDER BY coalesce(i.inspection_at, i.created_at) DESC, i.id DESC LIMIT 1) AS inspection_code,
                  (SELECT i.status FROM inspections i WHERE i.water_body_id = wb.id ORDER BY coalesce(i.inspection_at, i.created_at) DESC, i.id DESC LIMIT 1) AS inspection_status,
                  (SELECT coalesce(i.inspection_at, i.created_at) FROM inspections i WHERE i.water_body_id = wb.id ORDER BY coalesce(i.inspection_at, i.created_at) DESC, i.id DESC LIMIT 1) AS inspection_created_at,
                  (SELECT i.findings FROM inspections i WHERE i.water_body_id = wb.id ORDER BY coalesce(i.inspection_at, i.created_at) DESC, i.id DESC LIMIT 1) AS inspection_findings,
                  (SELECT q.sample_code FROM water_quality_readings q WHERE q.water_body_id = wb.id ORDER BY q.sampled_at DESC, q.id DESC LIMIT 1) AS sample_code,
                  (SELECT q.sampled_at FROM water_quality_readings q WHERE q.water_body_id = wb.id ORDER BY q.sampled_at DESC, q.id DESC LIMIT 1) AS sampled_at,
                  (SELECT q.sampling_location FROM water_quality_readings q WHERE q.water_body_id = wb.id ORDER BY q.sampled_at DESC, q.id DESC LIMIT 1) AS sampling_location,
                  (SELECT q.provenance FROM water_quality_readings q WHERE q.water_body_id = wb.id ORDER BY q.sampled_at DESC, q.id DESC LIMIT 1) AS provenance,
                  (SELECT q.is_verified FROM water_quality_readings q WHERE q.water_body_id = wb.id ORDER BY q.sampled_at DESC, q.id DESC LIMIT 1) AS sample_verified,
                  (SELECT q.is_simulated FROM water_quality_readings q WHERE q.water_body_id = wb.id ORDER BY q.sampled_at DESC, q.id DESC LIMIT 1) AS sample_simulated,
                  (SELECT count(*) FROM water_quality_measurements m WHERE m.reading_id =
                   (SELECT q.id FROM water_quality_readings q WHERE q.water_body_id = wb.id ORDER BY q.sampled_at DESC, q.id DESC LIMIT 1)) AS measurement_count
                FROM water_bodies wb
                """;
    }

    private WaterbodySummary waterbodySummary(ResultSet rs, int row) throws SQLException {
        String inspectionCode = rs.getString("inspection_code");
        InspectionSnapshot inspection = inspectionCode == null ? null : new InspectionSnapshot(inspectionCode,
                rs.getString("inspection_status"), instant(rs, "inspection_created_at"), rs.getString("inspection_findings"));
        String sampleCode = rs.getString("sample_code");
        WaterQualitySnapshot sample = sampleCode == null ? null : new WaterQualitySnapshot(sampleCode, instant(rs, "sampled_at"),
                rs.getString("sampling_location"), rs.getString("provenance"), rs.getBoolean("sample_verified"),
                rs.getBoolean("sample_simulated"), rs.getInt("measurement_count"));
        return new WaterbodySummary(rs.getLong("id"), rs.getString("code"), rs.getString("name"), rs.getString("type"),
                rs.getDouble("latitude"), rs.getDouble("longitude"), rs.getLong("report_count"),
                rs.getLong("unresolved_count"), rs.getLong("resolved_count"), inspection, sample);
    }

    private MapSqlParameterSource dateParams(Instant fromDate, Instant toDate) {
        MapSqlParameterSource source = new MapSqlParameterSource();
        if (fromDate != null) source.addValue("fromDate", Timestamp.from(fromDate));
        if (toDate != null) source.addValue("toDate", Timestamp.from(toDate));
        return source;
    }

    private String dateWhere(String column, Instant fromDate, Instant toDate, MapSqlParameterSource params) {
        StringBuilder sql = new StringBuilder();
        if (fromDate != null) sql.append(" AND ").append(column).append(" >= :fromDate ");
        if (toDate != null) sql.append(" AND ").append(column).append(" < :toDate ");
        return sql.toString();
    }

    private String bucketUnit(String bucket) {
        return switch (bucket) {
            case "day" -> "day";
            case "week" -> "week";
            case "month" -> "month";
            default -> throw new IllegalArgumentException("Unsupported date bucket");
        };
    }

    private long number(Map<String, Object> values, String key) {
        return ((Number) values.get(key)).longValue();
    }

    private Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
