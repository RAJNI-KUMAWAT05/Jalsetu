package com.jalsetu;

import com.jalsetu.auth.BootstrapAdminProvisioner;
import com.jalsetu.auth.Role;
import com.jalsetu.auth.RoleRepository;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.Enums.RoleName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BootstrapAdminProvisionerTest {
    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final Role adminRole = Role.builder().id(1L).name(RoleName.ADMIN).build();

    @BeforeEach
    void setup() {
        when(roles.findByNameForUpdate(RoleName.ADMIN)).thenReturn(Optional.of(adminRole));
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void createsHashedAdminOnlyWhenNoAdminExistsAndRepeatedRunDoesNotDuplicate() {
        when(users.findByRoleNameAndActiveTrue(RoleName.ADMIN)).thenReturn(
                java.util.List.of(), java.util.List.of(User.builder().id(7L).role(adminRole).active(true).build()));
        when(users.findByEmailIgnoreCase("initial.authority@example.test")).thenReturn(Optional.empty());
        BootstrapAdminProvisioner provisioner = provisioner(true, "Initial Authority", "INITIAL.AUTHORITY@example.test", "A-strong-bootstrap-password-2026");

        provisioner.run(null);
        provisioner.run(null);

        var captor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(users, times(1)).save(captor.capture());
        User created = captor.getValue();
        assertThat(created.getRole()).isSameAs(adminRole);
        assertThat(created.getEmail()).isEqualTo("initial.authority@example.test");
        assertThat(created.getPasswordHash()).isNotEqualTo("A-strong-bootstrap-password-2026");
        assertThat(encoder.matches("A-strong-bootstrap-password-2026", created.getPasswordHash())).isTrue();
    }

    @Test
    void refusesToChangeExistingNonAdminAccountAndBootstrapCanBeDisabled() {
        when(users.findByRoleNameAndActiveTrue(RoleName.ADMIN)).thenReturn(java.util.List.of());
        when(users.findByEmailIgnoreCase("community@example.test"))
                .thenReturn(Optional.of(User.builder().id(9L).email("community@example.test").build()));
        BootstrapAdminProvisioner enabled = provisioner(true, "Configured Authority", "community@example.test", "A-strong-bootstrap-password-2026");

        assertThatThrownBy(() -> enabled.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Bootstrap email belongs to an existing non-ADMIN account; no account was changed.");
        verify(users, never()).save(any(User.class));

        // The enabled scenario above has already queried both repositories. Scope the
        // disabled-run assertion to interactions made by that invocation only.
        clearInvocations(users, roles);
        BootstrapAdminProvisioner disabled = provisioner(false, "", "", "");
        disabled.run(null);
        verifyNoInteractions(users, roles);
    }

    private BootstrapAdminProvisioner provisioner(boolean enabled, String name, String email, String password) {
        return new BootstrapAdminProvisioner(users, roles, encoder, enabled, name, email, password);
    }
}
