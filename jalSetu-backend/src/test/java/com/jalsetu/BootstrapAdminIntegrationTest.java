package com.jalsetu;

import com.jalsetu.auth.BootstrapAdminProvisioner;
import com.jalsetu.auth.Role;
import com.jalsetu.auth.RoleRepository;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.Enums.RoleName;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:jalsetu_bootstrap_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BootstrapAdminIntegrationTest {
    private static final String EMAIL = "initial.authority@jalsetu.test";
    private static final String TEST_PASSWORD = "Test-only-bootstrap-secret-2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactions;

    @BeforeEach
    void ensureRoles() {
        for (RoleName roleName : RoleName.values()) {
            if (roles.findByName(roleName).isEmpty()) {
                roles.save(Role.builder().name(roleName).description(roleName.name()).build());
            }
        }
    }

    @Test
    void bootstrapsOnceThenSupportsNormalLoginAndAuthenticatedRoleLookup() throws Exception {
        BootstrapAdminProvisioner provisioner = new BootstrapAdminProvisioner(users, roles, passwordEncoder,
                true, "Initial Authority", EMAIL, TEST_PASSWORD);
        transactions.executeWithoutResult(status -> provisioner.run(null));
        transactions.executeWithoutResult(status -> provisioner.run(null));

        var persisted = users.findByEmailIgnoreCase(EMAIL).orElseThrow();
        assertThat(persisted.getRole().getName()).isEqualTo(RoleName.ADMIN);
        assertThat(persisted.getPasswordHash()).isNotEqualTo(TEST_PASSWORD);
        assertThat(passwordEncoder.matches(TEST_PASSWORD, persisted.getPasswordHash())).isTrue();
        assertThat(users.countByRoleName(RoleName.ADMIN)).isEqualTo(1);

        var login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\",\"password\":\"" + TEST_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        String token = objectMapper.readTree(login.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Public Admin\",\"email\":\"public.admin@jalsetu.test\",\"password\":\"" + TEST_PASSWORD + "\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }
}
