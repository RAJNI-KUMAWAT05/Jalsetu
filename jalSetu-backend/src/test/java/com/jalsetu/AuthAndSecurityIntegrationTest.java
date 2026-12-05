package com.jalsetu;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jalsetu.auth.Role;
import com.jalsetu.auth.RoleRepository;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.Enums.RoleName;
import com.jalsetu.common.Enums.NotificationType;
import com.jalsetu.notification.Notification;
import com.jalsetu.notification.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.beans.factory.annotation.Value;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class AuthAndSecurityIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private NotificationRepository notificationRepository;
    @Value("${app.jwt.secret}") private String jwtSecret;

    @BeforeEach
    void setupRoles() {
        for (RoleName rn : RoleName.values()) {
            if (roleRepository.findByName(rn).isEmpty()) {
                roleRepository.save(Role.builder().name(rn).description(rn.name()).build());
            }
        }
    }

    @Test
    void registerLoginLogoutAndRoleAuthorization() throws Exception {
        // 1. Register citizen
        String registerBody = """
                {
                  "fullName": "Test Citizen",
                  "email": "citizen.test@jalsetu.in",
                  "phone": "+91 98260 00001",
                  "password": "Test-only-Password-2026!",
                  "role": "CITIZEN"
                }
                """;
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .with(distinctRegistrationAddress("citizen.test@jalsetu.in"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("CITIZEN"))
                .andReturn();

        JsonNode regJson = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String citizenToken = regJson.get("data").get("accessToken").asText();

        // 2. Citizen can access /api/auth/me
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("citizen.test@jalsetu.in"));

        // 3. Citizen is forbidden from admin-only /api/users
        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isForbidden());

        // 4. Citizen cannot access /api/inspections
        mockMvc.perform(get("/api/inspections")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isForbidden());

        // 5. Logout invalidates token -> subsequent request returns 401 Unauthorized
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isUnauthorized());

        // Unauthenticated request to protected endpoint returns 401 Unauthorized
        mockMvc.perform(get("/api/reports"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer malformed-token"))
                .andExpect(status().isUnauthorized());

        String expiredToken = Jwts.builder().subject("citizen.test@jalsetu.in")
                .issuedAt(Date.from(Instant.now().minusSeconds(120)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8))).compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        String forgedRoleToken = Jwts.builder().subject("citizen.test@jalsetu.in")
                .claim("role", "ADMIN")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8))).compact();
        mockMvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + forgedRoleToken))
                .andExpect(status().isForbidden());

        // 6. Login works
        String loginBody = """
                {
                  "email": "citizen.test@jalsetu.in",
                  "password": "Test-only-Password-2026!"
                }
                """;
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
    void unifiedLoginReturnsTheServerAssignedRoleAndRejectsInvalidCredentials() throws Exception {
        for (RoleName roleName : RoleName.values()) {
            String email = "unified." + roleName.name().toLowerCase() + "@jalsetu.in";
            if (userRepository.findByEmailIgnoreCase(email).isEmpty()) {
                userRepository.save(User.builder()
                        .fullName("Unified " + roleName.name())
                        .email(email)
                        .passwordHash(passwordEncoder.encode("Test-only-Password-2026!"))
                        .role(roleRepository.findByName(roleName).orElseThrow())
                        .active(true)
                        .build());
            }
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"Test-only-Password-2026!\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.user.role").value(roleName.name()))
                    .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
        }

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"unified.citizen@jalsetu.in\",\"password\":\"WrongTest-only-Password-2026!\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void publicRegistrationDefaultsToCitizenAndRejectsPrivilegedRoles() throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .with(distinctRegistrationAddress("default.citizen@jalsetu.test"))
                        .content("""
                                {"fullName":"Default Citizen","email":"default.citizen@jalsetu.test","phone":"+10000000001","password":"Test-only-Registration-2026"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.role").value("CITIZEN"));

        for (String role : new String[]{"ADMIN", "FIELD_OFFICER"}) {
            String rejectedEmail = "rejected." + role.toLowerCase() + "@jalsetu.test";
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .with(distinctRegistrationAddress(rejectedEmail))
                            .content("{\"fullName\":\"Rejected Signup\",\"email\":\"rejected." + role.toLowerCase()
                                    + "@jalsetu.test\",\"password\":\"Test-only-Registration-2026\",\"role\":\"" + role + "\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void adminCanListRegisteredCitizensAndManageTheirRoleAndStatus() throws Exception {
        String citizenEmail = "listed.citizen@jalsetu.test";
        MvcResult registration = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .with(distinctRegistrationAddress(citizenEmail))
                        .content("""
                                {"fullName":"Listed Citizen","email":"listed.citizen@jalsetu.test","password":"Test-only-Registration-2026","role":"CITIZEN"}
                                """))
                .andExpect(status().isCreated()).andReturn();
        String citizenToken = objectMapper.readTree(registration.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();

        String adminEmail = "user.management.admin@jalsetu.test";
        User admin = userRepository.findByEmailIgnoreCase(adminEmail).orElseGet(() -> userRepository.save(User.builder()
                .fullName("User Management Admin").email(adminEmail)
                .passwordHash(passwordEncoder.encode("Test-only-Password-2026!"))
                .role(roleRepository.findByName(RoleName.ADMIN).orElseThrow()).active(true).build()));
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + adminEmail + "\",\"password\":\"Test-only-Password-2026!\"}"))
                .andExpect(status().isOk()).andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();

        // Deterministic fixtures exercise every dynamic-filter combination.
        User searchCitizen = saveListingUser("Searchable Name", "unique.search.person@jalsetu.test", RoleName.CITIZEN);
        User otherCitizen = saveListingUser("Other Person", "unique.email.match@jalsetu.test", RoleName.CITIZEN);
        User searchOfficer = saveListingUser("Searchable Officer", "officer.search@jalsetu.test", RoleName.FIELD_OFFICER);

        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isForbidden());
        MvcResult listing = mockMvc.perform(get("/api/users").param("page", "0").param("size", "25")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.email=='" + citizenEmail + "')].role").value(org.hamcrest.Matchers.hasItem("CITIZEN")))
                .andReturn();
        // No filters and empty search both return successfully. Criteria predicates are omitted
        // entirely for blank search values, which avoids PostgreSQL nullable bind inference.
        mockMvc.perform(get("/api/users").param("page", "0").param("size", "25")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").isArray());
        mockMvc.perform(get("/api/users").param("search", "").param("size", "25")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").isArray());
        mockMvc.perform(get("/api/users").param("search", "   ").param("size", "25")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").isArray());
        mockMvc.perform(get("/api/users").param("search", "searchable").param("size", "25")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[?(@.id == " + searchCitizen.getId() + ")]").isNotEmpty())
                .andExpect(jsonPath("$.data.content[?(@.id == " + searchOfficer.getId() + ")]").isNotEmpty());
        mockMvc.perform(get("/api/users").param("search", "unique.email.match").param("size", "25")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[?(@.id == " + otherCitizen.getId() + ")]").isNotEmpty());
        mockMvc.perform(get("/api/users").param("role", "CITIZEN").param("size", "25")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[?(@.id == " + searchCitizen.getId() + ")]").isNotEmpty())
                .andExpect(jsonPath("$.data.content[?(@.id == " + searchOfficer.getId() + ")]").isEmpty());
        mockMvc.perform(get("/api/users").param("role", "FIELD_OFFICER").param("size", "25")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[?(@.id == " + searchOfficer.getId() + ")]").isNotEmpty())
                .andExpect(jsonPath("$.data.content[?(@.id == " + searchCitizen.getId() + ")]").isEmpty());
        mockMvc.perform(get("/api/users").param("role", "CITIZEN").param("search", "searchable")
                        .param("size", "25").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[?(@.id == " + searchCitizen.getId() + ")]").isNotEmpty())
                .andExpect(jsonPath("$.data.content[?(@.id == " + searchOfficer.getId() + ")]").isEmpty());
        mockMvc.perform(get("/api/users").param("page", "0").param("size", "1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.totalElements").isNumber());
        JsonNode sortedUsers = objectMapper.readTree(mockMvc.perform(get("/api/users").param("page", "0").param("size", "25")
                        .header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data").path("content");
        for (int index = 1; index < sortedUsers.size(); index++) {
            org.junit.jupiter.api.Assertions.assertFalse(sortedUsers.get(index - 1).path("createdAt").asText()
                    .compareTo(sortedUsers.get(index).path("createdAt").asText()) < 0,
                    "Users should be sorted by creation date descending");
        }
        JsonNode users = objectMapper.readTree(listing.getResponse().getContentAsString()).get("data").get("content");
        long citizenId = java.util.stream.StreamSupport.stream(users.spliterator(), false)
                .filter(user -> citizenEmail.equals(user.path("email").asText())).findFirst().orElseThrow().path("id").asLong();

        mockMvc.perform(patch("/api/users/{id}/role", citizenId).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"FIELD_OFFICER\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("FIELD_OFFICER"));
        mockMvc.perform(patch("/api/users/{id}/role", citizenId).header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/users/{id}/status", citizenId).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(false));
    }

    private User saveListingUser(String name, String email, RoleName roleName) {
        return userRepository.save(User.builder().fullName(name).email(email)
                .passwordHash(passwordEncoder.encode("Test-only-Password-2026!"))
                .role(roleRepository.findByName(roleName).orElseThrow()).active(true).build());
    }

    @Test
    void notificationReadStateAndRecipientOwnershipAreEnforced() throws Exception {
        String firstEmail = "notice.first@jalsetu.test";
        String secondEmail = "notice.second@jalsetu.test";
        String firstToken = registerAndGetToken(firstEmail);
        String secondToken = registerAndGetToken(secondEmail);
        User firstUser = userRepository.findByEmailIgnoreCase(firstEmail).orElseThrow();
        User secondUser = userRepository.findByEmailIgnoreCase(secondEmail).orElseThrow();
        Notification firstNotice = notificationRepository.save(Notification.builder().user(firstUser)
                .title("Report submitted").message("Your report is queued.").type(NotificationType.REPORT_SUBMITTED)
                .referenceType("REPORT").referenceId(901L).isRead(false).build());
        Notification otherNotice = notificationRepository.save(Notification.builder().user(secondUser)
                .title("Private update").message("Private notice").type(NotificationType.REPORT_SUBMITTED)
                .referenceType("REPORT").referenceId(902L).isRead(false).build());

        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[?(@.id == " + firstNotice.getId() + ")]").isNotEmpty())
                .andExpect(jsonPath("$.data.content[?(@.id == " + otherNotice.getId() + ")]").isEmpty());
        mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.unreadCount").value(1));
        mockMvc.perform(patch("/api/notifications/{id}/read", firstNotice.getId()).header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.isRead").value(true));
        mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.unreadCount").value(0));
        mockMvc.perform(patch("/api/notifications/{id}/read", otherNotice.getId()).header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void newCitizenRegistrationNotifiesAdminsOnly() throws Exception {
        String adminEmail = "registration.notice.admin@jalsetu.test";
        userRepository.save(User.builder().fullName("Registration Admin").email(adminEmail)
                .passwordHash(passwordEncoder.encode("Test-only-Password-2026!"))
                .role(roleRepository.findByName(RoleName.ADMIN).orElseThrow()).active(true).build());
        MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + adminEmail + "\",\"password\":\"Test-only-Password-2026!\"}"))
                .andExpect(status().isOk()).andReturn();
        String adminToken = objectMapper.readTree(login.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
        String citizenToken = registerAndGetToken("registration.notice.citizen@jalsetu.test");

        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[?(@.type == 'USER_REGISTERED')]").isNotEmpty());
        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[?(@.type == 'USER_REGISTERED')]").isEmpty());
    }

    private String registerAndGetToken(String email) throws Exception {
        MvcResult response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .with(distinctRegistrationAddress(email))
                        .content("{\"fullName\":\"Notice User\",\"email\":\"" + email
                                + "\",\"password\":\"Test-only-Registration-2026\",\"role\":\"CITIZEN\"}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(response.getResponse().getContentAsString()).get("data").get("accessToken").asText();
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor distinctRegistrationAddress(String email) {
        int octet = Math.floorMod(email.hashCode(), 254) + 1;
        return request -> { request.setRemoteAddr("198.51.100." + octet); return request; };
    }
}
