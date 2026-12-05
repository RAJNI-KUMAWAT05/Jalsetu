package com.jalsetu;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jalsetu.auth.Role;
import com.jalsetu.auth.RoleRepository;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.Enums.RoleName;
import com.jalsetu.common.Enums.PollutionCategory;
import com.jalsetu.common.Enums.ReportStatus;
import com.jalsetu.common.Enums.Severity;
import com.jalsetu.common.Enums.WaterBodyType;
import com.jalsetu.common.Enums.NotificationType;
import com.jalsetu.notification.NotificationRepository;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class ReportAndWorkflowIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private WaterBodyRepository waterBodyRepository;
    @Autowired private PollutionReportRepository reportRepository;
    @Autowired private NotificationRepository notificationRepository;

    private Long waterBodyId;

    @BeforeEach
    void setupData() {
        for (RoleName rn : RoleName.values()) {
            if (roleRepository.findByName(rn).isEmpty()) {
                roleRepository.save(Role.builder().name(rn).description(rn.name()).build());
            }
        }
        waterBodyId = waterBodyRepository.findByCode("WB-SHAHPURA-TEST")
                .orElseGet(() -> waterBodyRepository.save(WaterBody.builder()
                        .code("WB-SHAHPURA-TEST")
                        .name("Shahpura Lake")
                        .type(WaterBodyType.LAKE)
                        .latitude(23.2324)
                        .longitude(77.4026)
                        .isIllustrative(true)
                        .build()))
                .getId();
    }

    private String registerCitizenAndGetToken(String email) throws Exception {
        String body = String.format("""
                {"fullName":"Citizen User","email":"%s","password":"Test-only-Password-2026!","role":"CITIZEN"}
                """, email);
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data").get("accessToken").asText();
    }

    private String createPrivilegedUserAndLogin(String email, RoleName roleName) throws Exception {
        if (userRepository.findByEmailIgnoreCase(email).isEmpty()) {
            Role role = roleRepository.findByName(roleName).orElseThrow();
            userRepository.save(User.builder()
                    .fullName("Test " + roleName.name())
                    .email(email)
                    .passwordHash(passwordEncoder.encode("Test-only-Password-2026!"))
                    .role(role)
                    .active(true)
                    .build());
        }
        String loginBody = String.format("""
                {"email":"%s","password":"Test-only-Password-2026!"}
                """, email);
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data").get("accessToken").asText();
    }

    @Test
    void citizenReportSubmissionAndEndToEndResolutionWorkflow() throws Exception {
        // Privilege escalation check: self-registration as ADMIN must be rejected
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Attacker","email":"hacker@jalsetu.in","password":"Test-only-Password-2026!","role":"ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        String citizen1Token = registerCitizenAndGetToken("c1.wf@jalsetu.in");
        String citizen2Token = registerCitizenAndGetToken("c2.wf@jalsetu.in");
        String adminToken = createPrivilegedUserAndLogin("admin.wf@jalsetu.in", RoleName.ADMIN);
        String officerToken = createPrivilegedUserAndLogin("officer.wf@jalsetu.in", RoleName.FIELD_OFFICER);

        // 1. Citizen 1 submits a report with an image
        String reportJson = String.format("""
                {
                  "category": "SEWAGE_DISCHARGE",
                  "severity": "HIGH",
                  "description": "Untreated wastewater observed near east bank.",
                  "locationText": "Shahpura East Bank",
                  "latitude": 23.2328,
                  "longitude": 77.4041,
                  "waterBodyId": %d
                }
                """, waterBodyId);
        MockMultipartFile reportPart = new MockMultipartFile("report", "", "application/json", reportJson.getBytes());
        byte[] validJpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        MockMultipartFile imagePart = new MockMultipartFile("images", "evidence.jpg", "image/jpeg", validJpeg);

        // Spoofed image (invalid magic bytes) must be rejected with 400 Bad Request
        MockMultipartFile spoofedPart = new MockMultipartFile("images", "fake.jpg", "image/jpeg", new byte[]{1, 2, 3, 4});
        mockMvc.perform(multipart("/api/reports")
                        .file(reportPart)
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/reports")
                        .file(reportPart)
                        .file(spoofedPart)
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isBadRequest());

        // Invalid sort field must return 400 Bad Request
        mockMvc.perform(get("/api/reports?sortBy=nonExistentField")
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isBadRequest());

        MvcResult createRes = mockMvc.perform(multipart("/api/reports")
                        .file(reportPart)
                        .file(imagePart)
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.reportCode").isNotEmpty())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.isIllustrative").value(false))
                .andExpect(jsonPath("$.data.images.length()").value(1))
                .andReturn();

        long reportId = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("data").get("id").asLong();
        String reportCode = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("data").get("reportCode").asText();
        String uploadedFile = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .get("data").get("images").get(0).get("fileName").asText();
        User persistedReporter = userRepository.findByEmailIgnoreCase("c1.wf@jalsetu.in").orElseThrow();
        PollutionReport persistedReport = reportRepository.findById(reportId).orElseThrow();
        assertThat(persistedReport.getReporter().getId()).isEqualTo(persistedReporter.getId());
        assertThat(notificationRepository.existsByUserIdAndTypeAndReferenceTypeAndReferenceId(
                persistedReporter.getId(), NotificationType.REPORT_SUBMITTED, "REPORT", reportId)).isTrue();
        mockMvc.perform(get("/api/files/" + uploadedFile))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/files/" + uploadedFile)
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isOk());

        User citizenUser = userRepository.findByEmailIgnoreCase("c1.wf@jalsetu.in").orElseThrow();
        reportRepository.save(PollutionReport.builder()
                .reportCode("JS-9902")
                .reporter(citizenUser)
                .waterBody(waterBodyRepository.findById(waterBodyId).orElseThrow())
                .category(PollutionCategory.OTHER)
                .severity(Severity.LOW)
                .status(ReportStatus.PENDING_REVIEW)
                .description("Illustrative record for report list filtering test.")
                .locationText("Demonstration location")
                .latitude(23.2)
                .longitude(77.4)
                .isIllustrative(true)
                .build());

        // Persisted report is returned in the citizen's own list, but not to another citizen.
        mockMvc.perform(get("/api/reports")
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(reportId));
        mockMvc.perform(get("/api/reports")
                        .header("Authorization", "Bearer " + citizen2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(0));

        // Admin can list/filter all submitted reports and retrieve the full detail including images.
        mockMvc.perform(get("/api/reports?severity=HIGH&category=SEWAGE_DISCHARGE")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].reportCode").value(reportCode));
        mockMvc.perform(get("/api/reports").param("search", Long.toString(reportId))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(reportId));
        mockMvc.perform(get("/api/reports/" + reportId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.images.length()").value(1));

        // A second citizen's report is deliberately left unassigned for officer access checks.
        String unrelatedJson = """
                {"category":"OTHER","severity":"LOW","description":"Separate citizen observation for access control.",
                 "locationText":"Other site","latitude":23.2,"longitude":77.4}
                """;
        MockMultipartFile unrelatedPart = new MockMultipartFile("report", "", "application/json", unrelatedJson.getBytes());
        MvcResult unrelatedResult = mockMvc.perform(multipart("/api/reports")
                        .file(unrelatedPart)
                        .header("Authorization", "Bearer " + citizen2Token))
                .andExpect(status().isCreated()).andReturn();
        long unrelatedReportId = objectMapper.readTree(unrelatedResult.getResponse().getContentAsString()).get("data").get("id").asLong();

        mockMvc.perform(patch("/api/reports/" + reportId + "/status")
                        .header("Authorization", "Bearer " + citizen1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isForbidden());

        // 2. IDOR checks: Citizen 2 cannot view Citizen 1's report or its history
        mockMvc.perform(get("/api/reports/" + reportId)
                        .header("Authorization", "Bearer " + citizen2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/" + unrelatedReportId)
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/reports/" + reportId)
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/" + unrelatedReportId)
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/users/" + persistedReporter.getId() + "/role")
                        .header("Authorization", "Bearer " + citizen1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/reports/" + reportId + "/history")
                        .header("Authorization", "Bearer " + citizen2Token))
                .andExpect(status().isForbidden());

        // 3. Admin verifies report: SUBMITTED -> PENDING_REVIEW -> VERIFIED
        mockMvc.perform(patch("/api/reports/" + reportId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"PENDING_REVIEW","remarks":"Queued for review"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_REVIEW"));

        mockMvc.perform(patch("/api/reports/" + reportId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"VERIFIED","remarks":"Verified by authority"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("VERIFIED"));

        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isForbidden());

        // 4. Admin creates inspection (auto-transitions report to INSPECTION_ASSIGNED)
        MvcResult officerMe = mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + officerToken))
                .andReturn();
        long officerId = objectMapper.readTree(officerMe.getResponse().getContentAsString()).get("data").get("id").asLong();

        mockMvc.perform(post("/api/inspections")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"waterBodyId\":%d,\"assignedOfficerId\":%d}", waterBodyId, officerId)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/inspections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"waterBodyId\":%d,\"assignedOfficerId\":%d}", waterBodyId, persistedReporter.getId())))
                .andExpect(status().isBadRequest());

        MvcResult inspRes = mockMvc.perform(post("/api/inspections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {"reportId":%d,"assignedOfficerId":%d,"priority":"HIGH"}
                                """, reportId, officerId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ASSIGNED"))
                .andReturn();

        long inspId = objectMapper.readTree(inspRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        // Assignment is persisted on the selected inspection, scoped to the new officer,
        // and creates a durable assignment notification. Restore the original assignee
        // so the evidence and status workflow below continues against officerToken.
        String otherOfficerToken = createPrivilegedUserAndLogin("other.officer.wf@jalsetu.in", RoleName.FIELD_OFFICER);
        long otherOfficerId = objectMapper.readTree(mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + otherOfficerToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("data").get("id").asLong();
        mockMvc.perform(patch("/api/inspections/" + inspId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedOfficerId\":" + otherOfficerId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(inspId))
                .andExpect(jsonPath("$.data.assignedOfficerId").value(otherOfficerId));
        mockMvc.perform(get("/api/inspections").header("Authorization", "Bearer " + otherOfficerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].id").value(inspId));
        assertThat(notificationRepository.existsByUserIdAndTypeAndReferenceTypeAndReferenceId(
                otherOfficerId, NotificationType.INSPECTION_ASSIGNED, "INSPECTION", inspId)).isTrue();
        mockMvc.perform(patch("/api/inspections/" + inspId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedOfficerId\":" + officerId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedOfficerId").value(officerId));

        mockMvc.perform(get("/api/inspections").header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(inspId));
        mockMvc.perform(get("/api/reports/" + reportId).header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk());
        PollutionReport linkedReport = reportRepository.findById(reportId).orElseThrow();
        User selectedOtherOfficer = userRepository.findById(otherOfficerId).orElseThrow();
        linkedReport.setAssignedOfficer(selectedOtherOfficer);
        reportRepository.save(linkedReport);
        // Inspection assignment remains authoritative for the latest linked inspection,
        // even if a legacy report row retained a stale officer foreign key.
        mockMvc.perform(get("/api/reports/" + reportId).header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/reports/" + reportId).header("Authorization", "Bearer " + otherOfficerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/" + reportId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        linkedReport.setAssignedOfficer(userRepository.findById(officerId).orElseThrow());
        reportRepository.save(linkedReport);
        User renamedOfficer = userRepository.findById(officerId).orElseThrow();
        String originalOfficerName = renamedOfficer.getFullName();
        renamedOfficer.setFullName(originalOfficerName + " Updated Display Name");
        userRepository.save(renamedOfficer);
        mockMvc.perform(get("/api/inspections/" + inspId).header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.assignedOfficerId").value(officerId));
        mockMvc.perform(get("/api/reports/" + reportId).header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk());
        renamedOfficer.setFullName(originalOfficerName);
        userRepository.save(renamedOfficer);
        mockMvc.perform(patch("/api/reports/" + unrelatedReportId + "/status")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PENDING_REVIEW\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isForbidden());

        // 5. Officer uploads evidence & completes inspection
        byte[] validPng = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        MockMultipartFile evidencePart = new MockMultipartFile("images", "field.png", "image/png", validPng);
        mockMvc.perform(patch("/api/inspections/" + inspId)
                        .header("Authorization", "Bearer " + otherOfficerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/inspections/" + inspId + "/evidence")
                        .file(evidencePart)
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(patch("/api/inspections/" + inspId)
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"IN_PROGRESS"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.startedAt").isNotEmpty());

        mockMvc.perform(patch("/api/inspections/" + inspId)
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"findings":"Confirmed inlet blockage","recommendedAction":"Clear silt","observedSeverity":"HIGH","correctiveActionRequired":true,"additionalObservations":"Blocked inlet with accumulated litter"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.findings").value("Confirmed inlet blockage"));
        mockMvc.perform(get("/api/inspections/" + inspId).header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.observedSeverity").value("HIGH"));
        mockMvc.perform(patch("/api/inspections/" + inspId)
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY_FOR_REVIEW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("READY_FOR_REVIEW"));

        mockMvc.perform(patch("/api/inspections/" + inspId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"APPROVED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(get("/api/reports/" + reportId).header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACTION_IN_PROGRESS"));
        mockMvc.perform(post("/api/reports/" + reportId + "/resolution-request")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolutionSummary\":\"Inlet cleared and final site condition verified.\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/reports/" + reportId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isBadRequest());

        // 6. Admin creates corrective action, officer cannot approve, admin approves, report resolves
        MvcResult actionRes = mockMvc.perform(post("/api/actions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {"reportId":%d,"inspectionId":%d,"title":"Clear inlet","description":"Remove silt","responsibleTeam":"BMC Team","priority":"HIGH"}
                                """, reportId, inspId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();

        long actionId = objectMapper.readTree(actionRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        mockMvc.perform(get("/api/inspections/" + inspId).header("Authorization", "Bearer " + otherOfficerToken))
                .andExpect(status().isForbidden());
        MvcResult unrelatedActionResult = mockMvc.perform(post("/api/actions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"title\":\"Unrelated action\",\"description\":\"Not assigned to this officer\",\"responsibleTeam\":\"Authority\",\"assignedOfficerId\":%d}", otherOfficerId)))
                .andExpect(status().isCreated()).andReturn();
        long unrelatedActionId = objectMapper.readTree(unrelatedActionResult.getResponse().getContentAsString()).get("data").get("id").asLong();
        mockMvc.perform(patch("/api/actions/" + unrelatedActionId)
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/actions").header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1));

        mockMvc.perform(patch("/api/actions/" + actionId)
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        mockMvc.perform(patch("/api/actions/" + actionId)
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"COMPLETED","completionNotes":"Work completed and inspected","workLocationConfirmed":true}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/actions/" + actionId + "/evidence")
                        .file(new MockMultipartFile("images", "action.png", "image/png", validPng))
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(patch("/api/actions/" + actionId)
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"APPROVED"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/actions/" + actionId)
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"COMPLETED","completionNotes":"Work completed and inspected","workLocationConfirmed":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(patch("/api/actions/" + actionId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"APPROVED","reviewNotes":"Verified completion evidence"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // Corrective action approval does not resolve the pollution report by itself.
        mockMvc.perform(get("/api/reports/" + reportId)
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACTION_IN_PROGRESS"));

        mockMvc.perform(multipart("/api/reports/" + reportId + "/resolution-evidence")
                        .file(new MockMultipartFile("images", "resolution.png", "image/png", validPng))
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data[0].evidenceType").value("RESOLUTION"));

        mockMvc.perform(post("/api/reports/" + reportId + "/resolution-request")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolutionSummary\":\"Inlet cleared, waste removed and final site condition verified.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resolutionRequestedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.resolutionReviewStatus").value("REQUESTED"));
        mockMvc.perform(post("/api/reports/" + reportId + "/resolution-reject")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNotes\":\"Please add a clear final shoreline photo.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resolutionReviewStatus").value("REJECTED"))
                .andExpect(jsonPath("$.data.resolutionReviewNotes").value("Please add a clear final shoreline photo."));
        mockMvc.perform(multipart("/api/reports/" + reportId + "/resolution-evidence")
                        .file(new MockMultipartFile("images", "resolution-after-review.png", "image/png", validPng))
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/reports/" + reportId + "/resolution-request")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolutionSummary\":\"Final shoreline photo added; inlet cleared and site verified.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resolutionReviewStatus").value("REQUESTED"));
        mockMvc.perform(post("/api/reports/" + reportId + "/resolve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolutionSummary\":\"Approved after review of field evidence and corrective action.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"))
                .andExpect(jsonPath("$.data.resolvedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.resolutionReviewStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.resolvedByName").value("Test ADMIN"));

        mockMvc.perform(get("/api/reports/" + reportId + "/history")
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(11)))
                .andExpect(jsonPath("$.data[?(@.remarks =~ /.*Inspection findings submitted.*/)]").isNotEmpty())
                .andExpect(jsonPath("$.data[?(@.remarks =~ /.*Inspection findings approved.*/)]").isNotEmpty());

        mockMvc.perform(get("/api/dashboard/citizen").header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalReports").isNumber())
                .andExpect(jsonPath("$.data.pendingCleanups").isNumber())
                .andExpect(jsonPath("$.data.rewardCredits").isNumber());
        mockMvc.perform(get("/api/dashboard/officer").header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.inspectionsByStatus.READY_FOR_REVIEW").isNumber())
                .andExpect(jsonPath("$.data.assignedReports").isNumber())
                .andExpect(jsonPath("$.data.pendingCleanupReviews").isNumber());
        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.type == 'ISSUE_RESOLVED')]").isNotEmpty());
        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.type == 'ACTION_ASSIGNED')]").isNotEmpty());
        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.type == 'INSPECTION_REVIEW')]").isNotEmpty());
    }

    @Test
    void authorityCanReassignAnInspectionReportAndHistoryTracksTheChange() throws Exception {
        String citizenToken = registerCitizenAndGetToken("reassign.citizen@jalsetu.in");
        String adminToken = createPrivilegedUserAndLogin("reassign.admin@jalsetu.in", RoleName.ADMIN);
        String firstOfficerToken = createPrivilegedUserAndLogin("reassign.first@jalsetu.in", RoleName.FIELD_OFFICER);
        String nextOfficerToken = createPrivilegedUserAndLogin("reassign.next@jalsetu.in", RoleName.FIELD_OFFICER);
        long firstOfficerId = objectMapper.readTree(mockMvc.perform(get("/api/auth/me")
                .header("Authorization", "Bearer " + firstOfficerToken)).andReturn().getResponse()
                .getContentAsString()).get("data").get("id").asLong();
        long nextOfficerId = objectMapper.readTree(mockMvc.perform(get("/api/auth/me")
                .header("Authorization", "Bearer " + nextOfficerToken)).andReturn().getResponse()
                .getContentAsString()).get("data").get("id").asLong();
        MockMultipartFile reportPart = new MockMultipartFile("report", "", "application/json", """
                {"category":"OTHER","severity":"MEDIUM","description":"A new field verification report.",
                 "locationText":"Test shoreline","latitude":23.23,"longitude":77.40}
                """.getBytes());
        long reportId = objectMapper.readTree(mockMvc.perform(multipart("/api/reports").file(reportPart)
                        .header("Authorization", "Bearer " + citizenToken)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("data").get("id").asLong();
        for (String status : List.of("PENDING_REVIEW", "VERIFIED", "INSPECTION_ASSIGNED")) {
            String body = status.equals("INSPECTION_ASSIGNED")
                    ? "{\"status\":\"INSPECTION_ASSIGNED\",\"assignedOfficerId\":" + firstOfficerId + "}"
                    : "{\"status\":\"" + status + "\"}";
            mockMvc.perform(patch("/api/reports/" + reportId + "/status")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(patch("/api/reports/" + reportId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INSPECTION_ASSIGNED\",\"assignedOfficerId\":" + nextOfficerId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedOfficerId").value(nextOfficerId));
        mockMvc.perform(get("/api/reports/" + reportId)
                        .header("Authorization", "Bearer " + firstOfficerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/" + reportId)
                        .header("Authorization", "Bearer " + nextOfficerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/reports/" + reportId + "/history")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.remarks =~ /.*Reassigned.*/)]").isNotEmpty());
    }

    @Test
    void cleanupEvidenceRequiresReviewBeforeCreditsAndPreventsDuplicateReward() throws Exception {
        String citizenToken = registerCitizenAndGetToken("cleanup.workflow@jalsetu.in");
        String officerToken = createPrivilegedUserAndLogin("cleanup.officer@jalsetu.in", RoleName.FIELD_OFFICER);
        String adminToken = createPrivilegedUserAndLogin("cleanup.admin@jalsetu.in", RoleName.ADMIN);
        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};
        MockMultipartFile details = new MockMultipartFile("contribution", "", "application/json", """
                {"description":"Removed plastic waste from the lake edge.","category":"PLASTIC_WASTE","locationText":"North embankment","latitude":23.24,"longitude":77.41}
                """.getBytes());
        MockMultipartFile hazardousDetails = new MockMultipartFile("contribution", "", "application/json", """
                {"description":"Found an unknown chemical container near the lake edge.","category":"OTHER","locationText":"North embankment","latitude":23.24,"longitude":77.41}
                """.getBytes());
        mockMvc.perform(multipart("/api/cleanup-contributions")
                        .file(hazardousDetails)
                        .file(new MockMultipartFile("beforePhotos", "before.jpg", "image/jpeg", jpeg))
                        .file(new MockMultipartFile("afterPhotos", "after.jpg", "image/jpeg", jpeg))
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isBadRequest());
        byte[] mp4 = new byte[]{0, 0, 0, 16, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
        MvcResult submitted = mockMvc.perform(multipart("/api/cleanup-contributions")
                        .file(details)
                        .file(new MockMultipartFile("beforePhotos", "before.jpg", "image/jpeg", jpeg))
                        .file(new MockMultipartFile("afterPhotos", "after.jpg", "image/jpeg", jpeg))
                        .file(new MockMultipartFile("video", "cleanup.mp4", "video/mp4", mp4))
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.evidence.length()").value(3))
                .andExpect(jsonPath("$.data.evidence[2].stage").value("VIDEO"))
                .andReturn();
        long id = objectMapper.readTree(submitted.getResponse().getContentAsString()).get("data").get("id").asLong();
        long assignedOfficerId = objectMapper.readTree(submitted.getResponse().getContentAsString())
                .get("data").get("assignedOfficerId").asLong();
        String unassignedOfficerToken = createPrivilegedUserAndLogin("cleanup.unassigned@jalsetu.in", RoleName.FIELD_OFFICER);
        mockMvc.perform(get("/api/cleanup-contributions/" + id + "/history")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(patch("/api/cleanup-contributions/" + id + "/review")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/cleanup-contributions/" + id + "/assignment")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"officerId\":" + assignedOfficerId + "}"))
                .andExpect(status().isForbidden());

        User assignedOfficer = userRepository.findById(assignedOfficerId).orElseThrow();
        String assignedOfficerToken = createPrivilegedUserAndLogin(assignedOfficer.getEmail(), RoleName.FIELD_OFFICER);
        mockMvc.perform(get("/api/cleanup-contributions").header("Authorization", "Bearer " + assignedOfficerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id == " + id + ")]").isNotEmpty());
        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + assignedOfficerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.referenceType == 'CLEANUP' && @.referenceId == " + id + ")]").isNotEmpty());
        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.referenceType == 'CLEANUP' && @.referenceId == " + id + ")]").isNotEmpty());

        mockMvc.perform(get("/api/cleanup-contributions/rewards/history")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(patch("/api/cleanup-contributions/" + id + "/review")
                        .header("Authorization", "Bearer " + assignedOfficerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"reviewNotes\":\"Before and after evidence verified\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.creditsAwarded").value(100))
                .andExpect(jsonPath("$.data.reviewedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.reviewedById").value(assignedOfficerId));
        mockMvc.perform(patch("/api/cleanup-contributions/" + id + "/review")
                        .header("Authorization", "Bearer " + assignedOfficerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/cleanup-contributions/rewards/history")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].credits").value(100));
        mockMvc.perform(get("/api/cleanup-contributions/" + id + "/history")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[2].toStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data[3].remarks").value("100 reward credits issued"));
        mockMvc.perform(get("/api/cleanup-contributions/" + id + "/history")
                        .header("Authorization", "Bearer " + unassignedOfficerToken))
                .andExpect(status().isForbidden());
    }
}
