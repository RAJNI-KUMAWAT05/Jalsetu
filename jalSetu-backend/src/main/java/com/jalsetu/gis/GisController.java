package com.jalsetu.gis;

import com.jalsetu.common.ApiResponse;
import com.jalsetu.common.BadRequestException;
import com.jalsetu.common.Enums.ReportStatus;
import com.jalsetu.common.Enums.Severity;
import com.jalsetu.common.Enums.PollutionCategory;
import com.jalsetu.report.PollutionReport;
import com.jalsetu.report.PollutionReportRepository;
import com.jalsetu.waterbody.WaterBody;
import com.jalsetu.waterbody.WaterBodyRepository;
import com.jalsetu.waterquality.WaterQualityReading;
import com.jalsetu.waterquality.WaterQualityReadingRepository;
import com.jalsetu.hotspot.Hotspot;
import com.jalsetu.hotspot.HotspotRepository;
import com.jalsetu.inspection.Inspection;
import com.jalsetu.inspection.InspectionRepository;
import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.common.Enums.RoleName;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import javax.sql.DataSource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * GIS endpoints return GeoJSON FeatureCollections for the React Leaflet map.
 * OpenStreetMap is used as the basemap.
 * Never invents verified lake boundaries or pollution sources.
 * Illustrative data is clearly labelled.
 */
@RestController
@RequestMapping("/api/gis")
@RequiredArgsConstructor
public class GisController {

    private final WaterBodyRepository waterBodyRepository;
    private final PollutionReportRepository reportRepository;
    private final WaterQualityReadingRepository readingRepository;
    private final HotspotRepository hotspotRepository;
    private final InspectionRepository inspectionRepository;
    private final SecurityUtils securityUtils;
    private final EntityManager entityManager;
    private final DataSource dataSource;

    @GetMapping("/waterbodies")
    public ResponseEntity<ApiResponse<Map<String, Object>>> waterbodies() {
        List<WaterBody> bodies = waterBodyRepository.findAll();
        List<Map<String, Object>> features = bodies.stream().map(wb -> feature(
                wb.getLatitude(), wb.getLongitude(),
                Map.of("id", wb.getId(), "code", wb.getCode(), "name", wb.getName(),
                        "type", wb.getType().name(), "isIllustrative", wb.getIsIllustrative(),
                        "boundaryNote", Optional.ofNullable(wb.getBoundaryNote()).orElse(""),
                        "layerType", "waterbody")
        )).toList();
        return ResponseEntity.ok(ApiResponse.ok(featureCollection(features)));
    }

    @GetMapping("/reports")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reports(
            @RequestParam(required = false) Long waterBodyId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) java.time.Instant fromDate,
            @RequestParam(required = false) java.time.Instant toDate,
            @RequestParam(required = false) Double minLat,
            @RequestParam(required = false) Double maxLat,
            @RequestParam(required = false) Double minLng,
            @RequestParam(required = false) Double maxLng,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "250") int size) {
        ReportStatus parsedStatus = parseEnum(status, ReportStatus.class, "status");
        Severity parsedSeverity = parseEnum(severity, Severity.class, "severity");
        PollutionCategory parsedCategory = parseEnum(category, PollutionCategory.class, "category");
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) throw new BadRequestException("fromDate must be before toDate");
        validateBounds(minLat, maxLat, minLng, maxLng);
        Specification<PollutionReport> filters = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (hasAuthenticatedRole(RoleName.CITIZEN)) {
                predicates.add(cb.equal(root.get("reporter").get("id"), securityUtils.getCurrentPrincipal().getId()));
                predicates.add(cb.isFalse(root.get("isIllustrative")));
            } else if (hasAuthenticatedRole(RoleName.FIELD_OFFICER)) {
                predicates.add(cb.equal(root.get("assignedOfficer").get("id"), securityUtils.getCurrentPrincipal().getId()));
                predicates.add(cb.isFalse(root.get("isIllustrative")));
            }
            if (waterBodyId != null) predicates.add(cb.equal(root.get("waterBody").get("id"), waterBodyId));
            if (parsedStatus != null) predicates.add(cb.equal(root.get("status"), parsedStatus));
            if (parsedSeverity != null) predicates.add(cb.equal(root.get("severity"), parsedSeverity));
            if (parsedCategory != null) predicates.add(cb.equal(root.get("category"), parsedCategory));
            if (fromDate != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate));
            if (toDate != null) predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toDate));
            if (minLat != null) predicates.add(cb.greaterThanOrEqualTo(root.get("latitude"), minLat));
            if (maxLat != null) predicates.add(cb.lessThanOrEqualTo(root.get("latitude"), maxLat));
            if (minLng != null) predicates.add(cb.greaterThanOrEqualTo(root.get("longitude"), minLng));
            if (maxLng != null) predicates.add(cb.lessThanOrEqualTo(root.get("longitude"), maxLng));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        Page<PollutionReport> result = reportRepository.findAll(filters,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 500)),
                        Sort.by(Sort.Direction.DESC, "createdAt")));
        List<PollutionReport> reports = result.getContent();
        List<Map<String, Object>> features = reports.stream().map(r -> feature(
                r.getLatitude(), r.getLongitude(),
                Map.of("reportCode", r.getReportCode(),
                        "category", r.getCategory().name(), "severity", r.getSeverity().name(),
                        "status", r.getStatus().name(), "createdAt", r.getCreatedAt().toString(),
                        "isIllustrative", r.getIsIllustrative(), "layerType", "report")
        )).toList();
        Map<String, Object> collection = featureCollection(features);
        collection.put("page", result.getNumber());
        collection.put("size", result.getSize());
        collection.put("totalElements", result.getTotalElements());
        collection.put("hasNext", result.hasNext());
        return ResponseEntity.ok(ApiResponse.ok(collection));
    }

    @GetMapping("/nearby")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> nearby(
            @RequestParam double lat,
            @RequestParam double lng,
            @RequestParam(defaultValue = "5.0") double radiusKm,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "200") int size) {
        if (!Double.isFinite(lat) || !Double.isFinite(lng) || lat < -90 || lat > 90 || lng < -180 || lng > 180
                || !Double.isFinite(radiusKm) || radiusKm <= 0 || radiusKm > 5) {
            throw new BadRequestException("Provide valid coordinates and a radius up to 5 km");
        }
        if (page < 0 || size < 1) throw new BadRequestException("Page must be non-negative and size must be positive");
        int pageSize = Math.min(size, 200);
        if (page > 100_000) throw new BadRequestException("Page is outside the supported range");
        int pageNumber = page;
        long offset = (long) pageSize * pageNumber;
        List<Map<String, Object>> incidentRows = isPostgres()
                ? findNearbyPostgres(lat, lng, radiusKm, pageSize, offset)
                : findNearbyFallback(lat, lng, radiusKm, pageSize, offset);
        boolean hasMore = incidentRows.size() > pageSize;
        if (hasMore) incidentRows = incidentRows.subList(0, pageSize);
        List<Map<String, Object>> features = incidentRows.stream().map(row -> {
            double reportLat = (double) row.get("latitude");
            double reportLng = (double) row.get("longitude");
            Map<String, Object> properties = new LinkedHashMap<>(row);
            properties.remove("latitude");
            properties.remove("longitude");
            return feature(reportLat, reportLng, properties);
        }).toList();
        Map<String, Object> collection = featureCollection(features);
        collection.put("page", pageNumber);
        collection.put("size", pageSize);
        collection.put("hasMore", hasMore);
        List<Map<String, Object>> riskAreas = hotspotRepository.findAllByOrderByPriorityScoreDesc().stream()
                .filter(h -> !Boolean.TRUE.equals(h.getIsIllustrative()))
                .filter(h -> h.getLatitude() != null && h.getLongitude() != null)
                .map(h -> Map.entry(h, haversineKm(lat, lng, h.getLatitude(), h.getLongitude())))
                .filter(entry -> entry.getValue() <= radiusKm)
                .sorted(Comparator.comparingDouble(Map.Entry::getValue))
                .limit(200)
                .map(entry -> {
                    Hotspot hotspot = entry.getKey();
                    Map<String, Object> props = new LinkedHashMap<>();
                    props.put("id", "risk:" + hotspot.getHotspotCode());
                    props.put("hotspotCode", hotspot.getHotspotCode());
                    props.put("riskCategory", hotspot.getRiskCategory().name());
                    props.put("priorityScore", hotspot.getPriorityScore());
                    props.put("reportCount", hotspot.getReportCount());
                    props.put("calculatedAt", hotspot.getCalculatedAt().toString());
                    props.put("distanceKm", Math.round(entry.getValue() * 100.0) / 100.0);
                    props.put("provenance", "RULES_BASED_CALCULATION");
                    props.put("layerType", "calculated_risk_area");
                    return feature(hotspot.getLatitude(), hotspot.getLongitude(), props);
                }).toList();
        collection.put("riskAreas", riskAreas);
        return ResponseEntity.ok(ApiResponse.ok(collection));
    }

    /** Public GIS features contain only incident facts. Ownership and assignment APIs remain private. */
    private List<Map<String, Object>> findNearbyPostgres(double lat, double lng, double radiusKm,
                                                          int size, long offset) {
        Long userId = securityUtils.getCurrentPrincipal().getId();
        boolean admin = hasAuthenticatedRole(RoleName.ADMIN);
        double latitudeBuffer = radiusKm / 110.5 + 0.00001;
        double longitudeBuffer = Math.min(180.0, radiusKm / (111.0 * Math.max(0.0001, Math.cos(Math.toRadians(lat)))) + 0.00001);
        double bufferDegrees = Math.max(latitudeBuffer, longitudeBuffer);
        boolean safeIndexedBounds = Math.abs(lat) + latitudeBuffer < 90.0 && Math.abs(lng) + longitudeBuffer < 180.0;
        String visibility = admin ? "TRUE"
                : hasAuthenticatedRole(RoleName.CITIZEN)
                ? "(r.status <> 'REJECTED' OR r.reporter_id = :userId)"
                : "(r.status <> 'REJECTED' OR r.assigned_officer_id = :userId)";
        String sql = """
                SELECT r.report_code, CAST(r.category AS text), CAST(r.severity AS text), CAST(r.status AS text), r.created_at,
                       ST_Y(r.location) AS latitude, ST_X(r.location) AS longitude,
                       ST_Distance(r.location::geography,
                           ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography) / 1000.0 AS distance_km,
                       CASE WHEN :admin = TRUE THEN 'AUTHORITY'
                            WHEN r.reporter_id = :userId THEN 'OWN_REPORT'
                            WHEN r.assigned_officer_id = :userId THEN 'ASSIGNED_REPORT'
                            ELSE 'PUBLIC_INCIDENT' END AS visibility
                  FROM pollution_reports r
                 WHERE r.is_illustrative = FALSE AND r.location IS NOT NULL
                   AND (CAST(:useIndexedBounds AS boolean) = FALSE OR
                        r.location && ST_Expand(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326), :bufferDegrees))
                   AND (""" + visibility + ")\n" +
                "  AND ST_DWithin(r.location::geography, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, :radiusMeters)\n" +
                " ORDER BY distance_km ASC, r.created_at DESC, r.id ASC LIMIT :limit OFFSET :offset";
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("lat", lat).setParameter("lng", lng)
                .setParameter("radiusMeters", radiusKm * 1000.0)
                .setParameter("useIndexedBounds", safeIndexedBounds)
                .setParameter("bufferDegrees", bufferDegrees)
                .setParameter("userId", userId).setParameter("admin", admin)
                .setParameter("limit", size + 1).setParameter("offset", offset)
                .getResultList();
        return rows.stream().map(row -> incidentFeatureData(
                String.valueOf(row[0]), String.valueOf(row[1]), String.valueOf(row[2]),
                String.valueOf(row[3]), row[4], ((Number) row[5]).doubleValue(),
                ((Number) row[6]).doubleValue(), ((Number) row[7]).doubleValue(), String.valueOf(row[8]))).toList();
    }

    /** H2 test fallback mirrors role visibility and exact-distance ordering; production uses PostGIS above. */
    private List<Map<String, Object>> findNearbyFallback(double lat, double lng, double radiusKm, int size, long offset) {
        double latDelta = radiusKm / 111.0;
        double lngDelta = radiusKm / (111.0 * Math.max(0.1, Math.cos(Math.toRadians(lat))));
        Long userId = securityUtils.getCurrentPrincipal().getId();
        boolean admin = hasAuthenticatedRole(RoleName.ADMIN);
        Specification<PollutionReport> bounds = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("isIllustrative")));
            predicates.add(cb.isNotNull(root.get("latitude")));
            predicates.add(cb.isNotNull(root.get("longitude")));
            predicates.add(cb.greaterThanOrEqualTo(root.get("latitude"), lat - latDelta));
            predicates.add(cb.lessThanOrEqualTo(root.get("latitude"), lat + latDelta));
            predicates.add(cb.greaterThanOrEqualTo(root.get("longitude"), lng - lngDelta));
            predicates.add(cb.lessThanOrEqualTo(root.get("longitude"), lng + lngDelta));
            if (!admin) {
                var publicOrOwned = cb.or(cb.notEqual(root.get("status"), ReportStatus.REJECTED));
                if (hasAuthenticatedRole(RoleName.CITIZEN)) {
                    predicates.add(cb.or(publicOrOwned, cb.equal(root.get("reporter").get("id"), userId)));
                } else {
                    predicates.add(cb.or(publicOrOwned, cb.equal(root.get("assignedOfficer").get("id"), userId)));
                }
            }
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        List<Map<String, Object>> allNearby = reportRepository.findAll(bounds).stream()
                .map(r -> Map.entry(r, haversineKm(lat, lng, r.getLatitude(), r.getLongitude())))
                .filter(entry -> entry.getValue() <= radiusKm)
                .sorted(Comparator.<Map.Entry<PollutionReport, Double>>comparingDouble(Map.Entry::getValue)
                        .thenComparing(entry -> entry.getKey().getCreatedAt(), Comparator.reverseOrder()))
                .map(entry -> {
                    PollutionReport r = entry.getKey();
                    String access = admin ? "AUTHORITY"
                            : hasAuthenticatedRole(RoleName.CITIZEN) && Objects.equals(r.getReporter().getId(), userId) ? "OWN_REPORT"
                            : hasAuthenticatedRole(RoleName.FIELD_OFFICER) && r.getAssignedOfficer() != null && Objects.equals(r.getAssignedOfficer().getId(), userId) ? "ASSIGNED_REPORT"
                            : "PUBLIC_INCIDENT";
                    return incidentFeatureData(r.getReportCode(), r.getCategory().name(),
                            r.getSeverity().name(), r.getStatus().name(), r.getCreatedAt(), r.getLatitude(),
                            r.getLongitude(), entry.getValue(), access);
                }).toList();
        if (offset >= allNearby.size()) return List.of();
        int start = Math.toIntExact(offset);
        return allNearby.subList(start, Math.min(allNearby.size(), start + size + 1));
    }

    private Map<String, Object> incidentFeatureData(String reportCode, String category, String severity,
                                                      String status, Object createdAt, double lat, double lng,
                                                      double distanceKm, String visibility) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("id", "report:" + reportCode);
        properties.put("reportCode", reportCode);
        properties.put("category", category);
        properties.put("severity", severity);
        properties.put("status", status);
        properties.put("createdAt", createdAt instanceof java.time.Instant instant ? instant.toString()
                : createdAt instanceof java.sql.Timestamp timestamp ? timestamp.toInstant().toString() : createdAt.toString());
        properties.put("distanceKm", Math.round(distanceKm * 100.0) / 100.0);
        properties.put("visibility", visibility);
        properties.put("layerType", "reported_incident");
        properties.put("latitude", lat);
        properties.put("longitude", lng);
        return properties;
    }

    private boolean isPostgres() {
        try (var connection = dataSource.getConnection()) {
            return connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("postgresql");
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException("Unable to determine database type for nearby GIS query", ex);
        }
    }

    private <E extends Enum<E>> E parseEnum(String raw, Class<E> enumType, String paramName) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Enum.valueOf(enumType, raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid " + paramName + ": " + raw);
        }
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private void validateBounds(Double minLat, Double maxLat, Double minLng, Double maxLng) {
        boolean any = minLat != null || maxLat != null || minLng != null || maxLng != null;
        if (any && (minLat == null || maxLat == null || minLng == null || maxLng == null)) {
            throw new BadRequestException("Map bounds must include minLat, maxLat, minLng and maxLng");
        }
        if (any && (minLat < -90 || maxLat > 90 || minLat > maxLat || minLng < -180 || maxLng > 180 || minLng > maxLng)) {
            throw new BadRequestException("Map bounds are outside valid coordinate ranges");
        }
    }

    @GetMapping("/sampling-points")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> samplingPoints() {
        List<WaterQualityReading> readings = readingRepository.findAll();
        Map<String, Map<String, Object>> unique = new LinkedHashMap<>();
        for (WaterQualityReading r : readings) {
            if (!unique.containsKey(r.getSamplingLocation())) {
                unique.put(r.getSamplingLocation(), feature(
                        r.getLatitude(), r.getLongitude(),
                        Map.of("sampleCode", r.getSampleCode(),
                                "samplingLocation", r.getSamplingLocation(),
                                "waterBodyName", r.getWaterBody() != null ? r.getWaterBody().getName() : "",
                                "isSimulated", r.getIsSimulated(), "isVerified", r.getIsVerified(), "layerType", "sampling_point")
                ));
            }
        }
        return ResponseEntity.ok(ApiResponse.ok(featureCollection(new ArrayList<>(unique.values()))));
    }

    @GetMapping("/hotspots")
    public ResponseEntity<ApiResponse<Map<String, Object>>> hotspots() {
        List<Hotspot> hotspots = hotspotRepository.findAllByOrderByPriorityScoreDesc().stream()
                .filter(h -> !Boolean.TRUE.equals(h.getIsIllustrative()))
                .toList();
        List<Map<String, Object>> features = hotspots.stream().map(h -> feature(
                h.getLatitude(), h.getLongitude(),
                Map.of("id", h.getId(), "hotspotCode", h.getHotspotCode(),
                        "name", h.getName(), "priorityScore", h.getPriorityScore(),
                        "riskCategory", h.getRiskCategory().name(),
                        "reportCount", h.getReportCount(),
                        "isIllustrative", h.getIsIllustrative(), "layerType", "hotspot")
        )).toList();
        return ResponseEntity.ok(ApiResponse.ok(featureCollection(features)));
    }

    @GetMapping("/inspections")
    @PreAuthorize("hasAnyRole('ADMIN', 'FIELD_OFFICER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> inspections() {
        List<Inspection> inspections = securityUtils.hasRole(RoleName.FIELD_OFFICER)
                ? inspectionRepository.findByAssignedOfficerId(securityUtils.getCurrentPrincipal().getId())
                : inspectionRepository.findAll();
        List<Map<String, Object>> features = inspections.stream()
                .filter(i -> i.getLatitude() != null && i.getLongitude() != null)
                .map(i -> feature(
                        i.getLatitude(), i.getLongitude(),
                        Map.of("id", i.getId(), "inspectionCode", i.getInspectionCode(),
                                "status", i.getStatus().name(), "priority", i.getPriority().name(),
                                "layerType", "inspection")
                )).toList();
        return ResponseEntity.ok(ApiResponse.ok(featureCollection(features)));
    }

    @GetMapping("/all-layers")
    @PreAuthorize("isFullyAuthenticated()")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> allLayers() {
        List<Map<String, Object>> all = new ArrayList<>();

        List<WaterBody> bodies = waterBodyRepository.findAll();
        for (WaterBody wb : bodies) {
            all.add(feature(wb.getLatitude(), wb.getLongitude(),
                    Map.of("id", wb.getId(), "code", wb.getCode(), "name", wb.getName(),
                            "type", wb.getType().name(), "isIllustrative", wb.getIsIllustrative(),
                            "boundaryNote", Optional.ofNullable(wb.getBoundaryNote()).orElse(""),
                            "layerType", "waterbody")));
        }

        Specification<PollutionReport> visibleReports = (root, query, cb) -> {
            if (hasAuthenticatedRole(RoleName.CITIZEN)) {
                return cb.and(cb.equal(root.get("reporter").get("id"), securityUtils.getCurrentPrincipal().getId()),
                        cb.isFalse(root.get("isIllustrative")));
            }
            if (hasAuthenticatedRole(RoleName.FIELD_OFFICER)) {
                return cb.and(cb.equal(root.get("assignedOfficer").get("id"), securityUtils.getCurrentPrincipal().getId()),
                        cb.isFalse(root.get("isIllustrative")));
            }
            return cb.conjunction();
        };
        List<PollutionReport> reports = reportRepository.findAll(visibleReports);
        for (PollutionReport r : reports) {
            all.add(feature(r.getLatitude(), r.getLongitude(),
                    Map.of("id", r.getId(), "reportCode", r.getReportCode(),
                            "category", r.getCategory().name(), "severity", r.getSeverity().name(),
                            "status", r.getStatus().name(), "createdAt", r.getCreatedAt().toString(),
                            "isIllustrative", r.getIsIllustrative(), "layerType", "report")));
        }

        List<Hotspot> hotspots = hotspotRepository.findAllByOrderByPriorityScoreDesc();
        for (Hotspot h : hotspots) {
            all.add(feature(h.getLatitude(), h.getLongitude(),
                    Map.of("id", h.getId(), "hotspotCode", h.getHotspotCode(),
                            "name", h.getName(), "priorityScore", h.getPriorityScore(),
                            "riskCategory", h.getRiskCategory().name(),
                            "reportCount", h.getReportCount(),
                            "isIllustrative", h.getIsIllustrative(), "layerType", "hotspot")));
        }

        List<WaterQualityReading> readings = readingRepository.findAll();
        Set<String> seenLocations = new HashSet<>();
        for (WaterQualityReading r : readings) {
            if (seenLocations.add(r.getSamplingLocation())) {
                all.add(feature(r.getLatitude(), r.getLongitude(),
                        Map.of("sampleCode", r.getSampleCode(),
                                "samplingLocation", r.getSamplingLocation(),
                                "waterBodyName", r.getWaterBody() != null ? r.getWaterBody().getName() : "",
                                "isSimulated", r.getIsSimulated(),
                                "isVerified", r.getIsVerified(),
                                "layerType", "sampling_point")));
            }
        }

        if (org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication()
                .getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")
                        || a.getAuthority().equals("ROLE_FIELD_OFFICER"))) {
            List<Inspection> staffInspections = securityUtils.hasRole(RoleName.FIELD_OFFICER)
                    ? inspectionRepository.findByAssignedOfficerId(securityUtils.getCurrentPrincipal().getId())
                    : inspectionRepository.findAll();
            for (Inspection inspection : staffInspections) {
                if (inspection.getLatitude() != null && inspection.getLongitude() != null) {
                    all.add(feature(inspection.getLatitude(), inspection.getLongitude(),
                            Map.of("inspectionCode", inspection.getInspectionCode(),
                                    "status", inspection.getStatus().name(),
                                    "priority", inspection.getPriority().name(),
                                    "layerType", "inspection")));
                }
            }
        }

        return ResponseEntity.ok(ApiResponse.ok(featureCollection(all)));
    }

    private Map<String, Object> feature(double lat, double lng, Map<String, Object> properties) {
        Map<String, Object> geom = new LinkedHashMap<>();
        geom.put("type", "Point");
        geom.put("coordinates", List.of(lng, lat));

        Map<String, Object> feat = new LinkedHashMap<>();
        feat.put("type", "Feature");
        feat.put("geometry", geom);
        feat.put("properties", new LinkedHashMap<>(properties));
        return feat;
    }

    private boolean hasAuthenticatedRole(RoleName role) {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof com.jalsetu.auth.UserPrincipal
                && securityUtils.hasRole(role);
    }

    private Map<String, Object> featureCollection(List<Map<String, Object>> features) {
        Map<String, Object> fc = new LinkedHashMap<>();
        fc.put("type", "FeatureCollection");
        fc.put("features", features);
        return fc;
    }
}
