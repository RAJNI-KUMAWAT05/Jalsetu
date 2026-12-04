package com.jalsetu;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class SeedMigrationSecurityTest {
    @Test
    void freshSeedMigrationsDoNotCreateDemoAccountsOrUpdateTheirPasswords() throws IOException {
        String v2 = migration("V2__seed_reference_data.sql").toLowerCase();
        String v3 = migration("V3__fix_demo_passwords.sql").toLowerCase();
        String v7 = migration("V7__retire_seeded_accounts.sql").toLowerCase();

        assertThat(v2).doesNotContain("insert into users", "password_hash", "@jalsetu.in");
        assertThat(v3).doesNotContain("update users", "password_hash", "@jalsetu.in");
        assertThat(v7).contains("update users", "active = false", "password_hash", "@invalid.local")
                .doesNotContain("delete from users");
    }

    private String migration(String name) throws IOException {
        try (var stream = getClass().getResourceAsStream("/db/migration/" + name)) {
            if (stream == null) throw new IOException("Migration resource is missing: " + name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
