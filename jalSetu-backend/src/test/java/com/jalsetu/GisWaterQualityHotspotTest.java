package com.jalsetu;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jalsetu.auth.Role;
import com.jalsetu.auth.RoleRepository;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.Enums.*;
import com.jalsetu.hotspot.HotspotDtos.HotspotResponse;
import com.jalsetu.hotspot.HotspotScoringService;
import com.jalsetu.hotspot.HotspotRepository;
import com.jalsetu.report.PollutionReport;
import com.jalsetu.report.PollutionReportRepository;
import com.jalsetu.waterbody.WaterBody;
import com.jalsetu.waterbody.WaterBodyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class GisWaterQualityHotspotTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private HotspotScoringService hotspotScoringService;
    @Autowired private HotspotRepository hotspotRepository;
    @Autowired private WaterBodyRepository waterBodyRepository;
    @Autowired private PollutionReportRepository reportRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ObjectMapper objectMapper;

    @BeforeEach
    void setup() {
        Role citizenRole = roleRepository.findByName(RoleName.CITIZEN)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.CITIZEN).build()));
        User user = userRepository.findByEmailIgnoreCase("gis.test@jalsetu.in")
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("GIS Tester")
                        .email("gis.test@jalsetu.in")
                        .passwordHash(passwordEncoder.encode("Test-only-Password-2026!"))
                        .role(citizenRole)
                        .active(true)
                        .build()));

        WaterBody wb = waterBodyRepository.findByCode("WB-UPPER-TEST")
                .orElseGet(() -> waterBodyRepository.save(WaterBody.builder()
                        .code("WB-UPPER-TEST")
                        .name("Upper Lake Test")
                        .type(WaterBodyType.LAKE)
                        .latitude(23.2599)
                        .longitude(77.3621)
                        .isIllustrative(false)
                        .build()));
        wb.setIsIllustrative(false);
        wb = waterBodyRepository.save(wb);

        Role adminRole = roleRepository.findByName(RoleName.ADMIN)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.ADMIN).build()));
        if (userRepository.findByEmailIgnoreCase("gis.admin@jalsetu.in").isEmpty()) {
            userRepository.save(User.builder().fullName("GIS Authority").email("gis.admin@jalsetu.in")
                    .passwordHash(passwordEncoder.encode("Test-only-Password-2026!")).role(adminRole).active(true).build());
        }

        if (reportRepository.findByReportCode("JS-9901").isEmpty()) {
            reportRepository.save(PollutionReport.builder()
                    .reportCode("JS-9901")
                    .reporter(user)
                    .waterBody(wb)
                    .category(PollutionCategory.SEWAGE_DISCHARGE)
                    .severity(Severity.CRITICAL)
                    .status(ReportStatus.PENDING_REVIEW)
                    .description("Critical sewage discharge observed during test.")
                    .locationText("Upper Lake Test Shore")
                    .latitude(23.2599)
                    .longitude(77.3621)
                    .build());
        }
    }

    @Test
    void hotspotScoringProducesValidExplainableScore() {
        List<HotspotResponse> hotspots = hotspotScoringService.recalculateHotspots();
        assertThat(hotspots).isNotEmpty();
        HotspotResponse first = hotspots.get(0);
        assertThat(first.getPriorityScore()).isBetween(0.0, 100.0);
        assertThat(first.getContributingFactors()).isNotBlank();
        assertThat(first.getSuggestedAction()).isNotBlank();
        assertThat(hotspotRepository.findAll().stream().anyMatch(h -> h.getHotspotCode().startsWith("RPT-")
                && Math.abs(h.getLatitude() - 23.2599) < 0.001
                && Math.abs(h.getLongitude() - 77.3621) < 0.001)).isTrue();
    }

    @Test
    void targetedHotspotRecalculationTracksEvidenceAndRemovesRejectedOnlyHotspot() {
        User reporter = userRepository.findByEmailIgnoreCase("gis.test@jalsetu.in").orElseThrow();
        WaterBody isolated = waterBodyRepository.findByCode("WB-HOTSPOT-RECALC-TEST")
                .orElseGet(() -> waterBodyRepository.save(WaterBody.builder().code("WB-HOTSPOT-RECALC-TEST")
                        .name("Hotspot Recalculation Test").type(WaterBodyType.LAKE).latitude(23.3).longitude(77.4)
                        .isIllustrative(false).build()));
        PollutionReport report = reportRepository.findByReportCode("JS-REC-TEST")
                .orElseGet(() -> reportRepository.save(PollutionReport.builder().reportCode("JS-REC-TEST")
                        .reporter(reporter).waterBody(isolated).category(PollutionCategory.SEWAGE_DISCHARGE)
                        .severity(Severity.LOW).status(ReportStatus.VERIFIED).description("Test evidence")
                        .locationText("Test lake").latitude(23.3).longitude(77.4).isIllustrative(false).build()));

        hotspotScoringService.recalculateWaterBody(isolated.getId());
        String code = "HS-" + String.format("%02d", isolated.getId());
        double lowScore = hotspotRepository.findByHotspotCode(code).orElseThrow().getPriorityScore();
        report.setSeverity(Severity.CRITICAL);
        reportRepository.save(report);
        hotspotScoringService.recalculateWaterBody(isolated.getId());
        double highScore = hotspotRepository.findByHotspotCode(code).orElseThrow().getPriorityScore();
        assertThat(highScore).isGreaterThan(lowScore);

        report.setStatus(ReportStatus.REJECTED);
        reportRepository.save(report);
        hotspotScoringService.recalculateWaterBody(isolated.getId());
        assertThat(hotspotRepository.findByHotspotCode(code)).isEmpty();
    }

    @Test
    void gisAndDashboardEndpointsReturnValidResponses() throws Exception {
        mockMvc.perform(get("/api/gis/waterbodies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("FeatureCollection"));

        mockMvc.perform(get("/api/gis/reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.features[0].properties.locationText").doesNotExist())
                .andExpect(jsonPath("$.data.features[0].properties.description").doesNotExist())
                .andExpect(jsonPath("$.data.features[0].properties.reporterName").doesNotExist());

        mockMvc.perform(get("/api/gis/reports")
                        .param("minLat", "23.2139")
                        .param("maxLat", "23.28014")
                        .param("minLng", "77.335")
                        .param("maxLng", "77.45911")
                        .param("size", "500")
                        .param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("FeatureCollection"))
                .andExpect(jsonPath("$.data.size").value(500))
                .andExpect(jsonPath("$.data.hasNext").isBoolean());

        mockMvc.perform(get("/api/gis/all-layers"))
                .andExpect(status().isForbidden());

        MvcResult login = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"gis.test@jalsetu.in\",\"password\":\"Test-only-Password-2026!\"}"))
                .andExpect(status().isOk()).andReturn();
        String token = objectMapper.readTree(login.getResponse().getContentAsString()).get("data").get("accessToken").asText();
        mockMvc.perform(get("/api/gis/all-layers").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("FeatureCollection"));

        mockMvc.perform(get("/api/gis/nearby?lat=23.2599&lng=77.3621&radiusKm=5"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/gis/nearby?lat=23.2599&lng=77.3621&radiusKm=5")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("FeatureCollection"))
                .andExpect(jsonPath("$.data.features.length()").isNumber())
                .andExpect(jsonPath("$.data.features[0].properties.reportCode").value("JS-9901"))
                .andExpect(jsonPath("$.data.features[0].properties.severity").value("CRITICAL"))
                .andExpect(jsonPath("$.data.features[0].properties.distanceKm").value(0.0));
        mockMvc.perform(get("/api/gis/nearby?lat=23.2599&lng=77.3621&radiusKm=10")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/dashboard"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        MvcResult adminLogin = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"gis.admin@jalsetu.in\",\"password\":\"Test-only-Password-2026!\"}"))
                .andExpect(status().isOk()).andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString()).get("data").get("accessToken").asText();
        mockMvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalWaterBodies").isNumber())
                .andExpect(jsonPath("$.data.weeklyTrends.length()").value(7));

        mockMvc.perform(get("/api/dashboard/trends?days=7").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(7));
    }

    @Test
    void nearbyIncidentsAreSanitizedAndRoleScopedWithStablePaging() throws Exception {
        Role citizenRole = roleRepository.findByName(RoleName.CITIZEN).orElseThrow();
        Role officerRole = roleRepository.findByName(RoleName.FIELD_OFFICER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.FIELD_OFFICER).build()));
        User otherCitizen = userRepository.findByEmailIgnoreCase("private.reporter@jalsetu.in")
                .orElseGet(() -> userRepository.save(User.builder().fullName("Private Reporter Name")
                        .email("private.reporter@jalsetu.in").passwordHash(passwordEncoder.encode("Test-only-Password-2026!"))
                        .role(citizenRole).active(true).build()));
        User officer = userRepository.findByEmailIgnoreCase("gis.officer@jalsetu.in")
                .orElseGet(() -> userRepository.save(User.builder().fullName("GIS Officer")
                        .email("gis.officer@jalsetu.in").passwordHash(passwordEncoder.encode("Test-only-Password-2026!"))
                        .role(officerRole).active(true).build()));
        WaterBody waterBody = waterBodyRepository.findByCode("WB-UPPER-TEST").orElseThrow();
        saveReportIfMissing("JS-9902", otherCitizen, waterBody, ReportStatus.VERIFIED, null, 23.2600, 77.3622);
        saveReportIfMissing("JS-9903", otherCitizen, waterBody, ReportStatus.REJECTED, officer, 23.2601, 77.3623);
        saveReportIfMissing("JS-9905", otherCitizen, waterBody, ReportStatus.SUBMITTED, null, 23.3500, 77.4500);

        String citizenToken = loginToken("gis.test@jalsetu.in");
        String officerToken = loginToken("gis.officer@jalsetu.in");
        String adminToken = loginToken("gis.admin@jalsetu.in");

        JsonNode citizen = nearby(citizenToken, 0, 200);
        JsonNode publicFeature = featureByCode(citizen, "JS-9902");
        assertThat(publicFeature).isNotNull();
        assertThat(publicFeature.path("properties").path("id").asText()).isEqualTo("report:JS-9902");
        assertThat(publicFeature.path("properties").path("visibility").asText()).isEqualTo("PUBLIC_INCIDENT");
        assertSanitized(publicFeature);
        assertThat(featureByCode(citizen, "JS-9903")).isNull(); // Another reporter's rejected incident stays private.

        JsonNode officerFeatures = nearby(officerToken, 0, 200);
        JsonNode assignedRejected = featureByCode(officerFeatures, "JS-9903");
        assertThat(assignedRejected).isNotNull();
        assertThat(assignedRejected.path("properties").path("visibility").asText()).isEqualTo("ASSIGNED_REPORT");
        assertSanitized(assignedRejected);

        JsonNode adminFeatures = nearby(adminToken, 0, 200);
        assertThat(featureByCode(adminFeatures, "JS-9903")).isNotNull();
        assertThat(featureByCode(adminFeatures, "JS-9903").path("properties").path("visibility").asText())
                .isEqualTo("AUTHORITY");

        JsonNode firstPage = nearby(citizenToken, 0, 1);
        JsonNode secondPage = nearby(citizenToken, 1, 1);
        assertThat(firstPage.path("data").path("hasMore").asBoolean()).isTrue();
        assertThat(firstPage.path("data").path("features").get(0).path("properties").path("id").asText())
                .isNotEqualTo(secondPage.path("data").path("features").get(0).path("properties").path("id").asText());

        JsonNode movedLocation = nearby(citizenToken, 23.3500, 77.4500, 0, 200);
        assertThat(featureByCode(movedLocation, "JS-9905")).isNotNull();
        assertThat(featureByCode(movedLocation, "JS-9902")).isNull();
    }

    private void saveReportIfMissing(String code, User reporter, WaterBody waterBody, ReportStatus status,
                                     User assignedOfficer, double latitude, double longitude) {
        if (reportRepository.findByReportCode(code).isPresent()) return;
        reportRepository.save(PollutionReport.builder().reportCode(code).reporter(reporter).waterBody(waterBody)
                .assignedOfficer(assignedOfficer).category(PollutionCategory.SEWAGE_DISCHARGE)
                .severity(Severity.HIGH).status(status).description("Private description: reporter home address")
                .locationText("Private location text").latitude(latitude).longitude(longitude)
                .isIllustrative(false).build());
    }

    private String loginToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Test-only-Password-2026!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private JsonNode nearby(String token, int page, int size) throws Exception {
        return nearby(token, 23.2599, 77.3621, page, size);
    }

    private JsonNode nearby(String token, double latitude, double longitude, int page, int size) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/gis/nearby").param("lat", Double.toString(latitude))
                        .param("lng", Double.toString(longitude)).param("radiusKm", "5")
                        .param("page", Integer.toString(page)).param("size", Integer.toString(size))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode featureByCode(JsonNode response, String reportCode) {
        for (JsonNode feature : response.path("data").path("features")) {
            if (reportCode.equals(feature.path("properties").path("reportCode").asText())) return feature;
        }
        return null;
    }

    private void assertSanitized(JsonNode feature) {
        JsonNode properties = feature.path("properties");
        assertThat(properties.has("description")).isFalse();
        assertThat(properties.has("locationText")).isFalse();
        assertThat(properties.has("reporterName")).isFalse();
        assertThat(properties.has("reporterEmail")).isFalse();
        assertThat(properties.has("reporterId")).isFalse();
        assertThat(properties.has("evidence")).isFalse();
        assertThat(properties.has("images")).isFalse();
    }
}
