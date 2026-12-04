package com.jalsetu;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jalsetu.auth.Role;
import com.jalsetu.auth.RoleRepository;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.Enums.RoleName;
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
                        .content("""
                                {"fullName":"Default Citizen","email":"default.citizen@jalsetu.test","phone":"+10000000001","password":"Test-only-Registration-2026"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.role").value("CITIZEN"));

        for (String role : new String[]{"ADMIN", "FIELD_OFFICER"}) {
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"fullName\":\"Rejected Signup\",\"email\":\"rejected." + role.toLowerCase()
                                    + "@jalsetu.test\",\"password\":\"Test-only-Registration-2026\",\"role\":\"" + role + "\"}"))
                    .andExpect(status().isForbidden());
        }
    }
}
