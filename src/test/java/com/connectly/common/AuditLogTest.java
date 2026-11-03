package com.connectly.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuditLogTest {

    @Test
    void aLineHasTheActionAndKeyValuePairs() {
        assertThat(AuditLog.line("MUTE", new Object[]{"actor", 5L, "target", 9L, "minutes", 30}))
                .isEqualTo("AUDIT MUTE actor=5 target=9 minutes=30");
        assertThat(AuditLog.line("STARTED", new Object[]{})).isEqualTo("AUDIT STARTED");
    }

    @Test
    void lineBreaksFromClientsCannotForgeExtraLogLines() {
        String hostile = "victim@x.dev\nAUDIT ROLE_CHANGED actor=1 target=2 to=ADMIN\r\u0000";

        String line = AuditLog.line("LOGIN_FAILED", new Object[]{"email", hostile});

        assertThat(line).doesNotContain("\n").doesNotContain("\r").doesNotContain("\u0000");
        assertThat(line.lines().count()).isEqualTo(1);
    }

    @Test
    void longValuesAreCappedAndNullIsPrintable() {
        assertThat(AuditLog.safe("x".repeat(500))).hasSize(103).endsWith("...");
        assertThat(AuditLog.safe(null)).isEqualTo("null");
        assertThat(AuditLog.safe("naïve 😀")).isEqualTo("naïve 😀");
    }
}
