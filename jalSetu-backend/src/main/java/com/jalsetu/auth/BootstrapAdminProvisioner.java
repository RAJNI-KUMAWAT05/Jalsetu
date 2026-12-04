package com.jalsetu.auth;

import com.jalsetu.common.Enums.RoleName;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Slf4j
@Component
public class BootstrapAdminProvisioner implements ApplicationRunner {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean enabled;
    private String bootstrapName;
    private String bootstrapEmail;
    private String bootstrapPassword;

    public BootstrapAdminProvisioner(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap-admin.enabled:false}") boolean enabled,
            @Value("${app.bootstrap-admin.name:}") String bootstrapName,
            @Value("${app.bootstrap-admin.email:}") String bootstrapEmail,
            @Value("${app.bootstrap-admin.password:}") String bootstrapPassword) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.enabled = enabled;
        this.bootstrapName = bootstrapName;
        this.bootstrapEmail = bootstrapEmail;
        this.bootstrapPassword = bootstrapPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled) return;
        try {
            provisionIfMissing();
        } finally {
            bootstrapName = null;
            bootstrapEmail = null;
            bootstrapPassword = null;
        }
    }

    private void provisionIfMissing() {
        Role adminRole = roleRepository.findByNameForUpdate(RoleName.ADMIN)
                .orElseThrow(() -> new IllegalStateException("ADMIN role is missing; bootstrap provisioning stopped."));

        if (!userRepository.findByRoleNameAndActiveTrue(RoleName.ADMIN).isEmpty()) {
            log.info("Bootstrap ADMIN provisioning skipped because an ADMIN account already exists.");
            return;
        }

        String name = bootstrapName == null ? "" : bootstrapName.trim();
        String email = bootstrapEmail == null ? "" : bootstrapEmail.trim().toLowerCase(Locale.ROOT);
        String password = bootstrapPassword == null ? "" : bootstrapPassword;
        if (name.isBlank() || name.length() > 120 || !isValidEmail(email)
                || password.isBlank() || password.length() < 12) {
            throw new IllegalStateException("Bootstrap ADMIN configuration is incomplete or invalid; no account was created.");
        }

        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new IllegalStateException("Bootstrap email belongs to an existing non-ADMIN account; no account was changed.");
        }

        User admin = User.builder()
                .fullName(name)
                .email(email)
                .passwordHash(passwordEncoder.encode(password))
                .role(adminRole)
                .active(true)
                .build();
        userRepository.save(admin);
        log.info("Initial ADMIN account provisioned from bootstrap configuration.");
    }

    private boolean isValidEmail(String email) {
        return email.length() <= 180 && email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    }
}
