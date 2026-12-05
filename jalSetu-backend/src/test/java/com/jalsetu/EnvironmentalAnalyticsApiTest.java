package com.jalsetu;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jalsetu.auth.Role;
import com.jalsetu.auth.RoleRepository;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.Enums.PollutionCategory;
import com.jalsetu.common.Enums.ReportStatus;
import com.jalsetu.common.Enums.RoleName;
import com.jalsetu.common.Enums.Severity;
import com.jalsetu.common.Enums.WaterBodyType;
import com.jalsetu.report.PollutionReport;
import com.jalsetu.report.PollutionReportRepository;
import com.jalsetu.waterbody.WaterBody;
import com.jalsetu.waterbody.WaterBodyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class EnvironmentalAnalyticsApiTest {
    private static final String PASSWORD = "Test-only-Password-2026!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private WaterBodyRepository waterBodyRepository;
    @Autowired private PollutionReportRepository reportRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private String adminToken;
    private String citizenToken;
    private long waterBodyId;

    @BeforeEach
    void setUp() throws Exception {
        Role citizenRole = roleRepository.findByName(RoleName.CITIZEN)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.CITIZEN).build()));
        Role adminRole = roleRepository.findByName(RoleName.ADMIN)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.ADMIN).build()));
        User citizen = userRepository.findByEmailIgnoreCase("analytics.citizen@jalsetu.test")
                .orElseGet(() -> userRepository.save(User.builder().fullName("Analytics Citizen")
                        .email("analytics.citizen@jalsetu.test").passwordHash(passwordEncoder.encode(PASSWORD))
                        .role(citizenRole).active(true).build()));
        User admin = userRepository.findByEmailIgnoreCase("analytics.admin@jalsetu.test")
                .orElseGet(() -> userRepository.save(User.builder().fullName("Analytics Admin")
                        .email("analytics.admin@jalsetu.test").passwordHash(passwordEncoder.encode(PASSWORD))
                        .role(adminRole).active(true).build()));
        WaterBody waterBody = waterBodyRepository.findByCode("WB-ANALYTICS-TEST")
                .orElseGet(() -> waterBodyRepository.save(WaterBody.builder().code("WB-ANALYTICS-TEST")
                        .name("Analytics Test Lake").type(WaterBodyType.LAKE).latitude(23.25).longitude(77.36)
                        .isIllustrative(false).build()));
        waterBody.setIsIllustrative(false);
        waterBodyId = waterBodyRepository.save(waterBody).getId();
        if (reportRepository.findByReportCode("JS-ANALYTICS-TEST").isEmpty()) {
            reportRepository.save(PollutionReport.builder().reportCode("JS-ANALYTICS-TEST").reporter(citizen)
                    .waterBody(waterBody).category(PollutionCategory.SEWAGE_DISCHARGE).severity(Severity.HIGH)
                    .status(ReportStatus.SUBMITTED).description("Analytics integration test record")
                    .locationText("Analytics Test Lake shore").latitude(23.25).longitude(77.36).build());
        }
        adminToken = login("analytics.admin@jalsetu.test");
        citizenToken = login("analytics.citizen@jalsetu.test");
    }

    @Test
    void adminCanReadDatabaseAggregateAndWaterbodyEndpointsWithDateFilters() throws Exception {
        mockMvc.perform(get("/api/analytics/overview").param("fromDate", "2000-01-01T00:00:00Z")
                        .param("toDate", "2100-01-01T00:00:00Z").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalPollutionReports").value(1))
                .andExpect(jsonPath("$.data.highSeverityReports").value(1));
        mockMvc.perform(get("/api/analytics/severity-breakdown").param("fromDate", "2000-01-01T00:00:00Z")
                        .param("toDate", "2100-01-01T00:00:00Z").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.counts.HIGH").value(1));
        mockMvc.perform(get("/api/analytics/category-breakdown").param("fromDate", "2000-01-01T00:00:00Z")
                        .param("toDate", "2100-01-01T00:00:00Z").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.counts.SEWAGE_DISCHARGE").value(1));
        mockMvc.perform(get("/api/analytics/waterbodies").param("search", "Analytics Test")
                        .param("page", "0").param("size", "10").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1));
        mockMvc.perform(get("/api/analytics/waterbodies/{id}", waterBodyId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.waterbody.id").value(waterBodyId));
    }

    @Test
    void citizenCannotAccessAnalyticsEndpoints() throws Exception {
        mockMvc.perform(get("/api/analytics/overview").header("Authorization", bearer(citizenToken)))
                .andExpect(status().isForbidden());
    }

    private String login(String email) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).path("data").path("accessToken").asText();
    }

    private String bearer(String token) { return "Bearer " + token; }
}
