package com.connectly.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class PlaceholderSecretsCheckTest {

    @Test
    void theExamplePlaceholdersAreFlagged() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("app.jwt.secret", "change-me-to-a-long-random-string-of-at-least-32-chars")
                .withProperty("spring.datasource.password", "change-me")
                .withProperty("app.admin.password", "change-me-too");

        assertThat(new PlaceholderSecretsCheck(env).weakSettings())
                .containsExactly("app.jwt.secret", "spring.datasource.password", "app.admin.password");
    }

    @Test
    void veryCommonPasswordsAreFlaggedIgnoringCase() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.datasource.password", "Password")
                .withProperty("app.admin.password", "ADMIN");

        assertThat(new PlaceholderSecretsCheck(env).weakSettings())
                .containsExactly("spring.datasource.password", "app.admin.password");
    }

    @Test
    void realLookingSecretsAndMissingOnesAreNotFlagged() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("app.jwt.secret", "Zk3p9XvQ7mLw2RtYb8NcHs5JdFa1UeGo6KiTn4Vx")
                .withProperty("app.admin.password", "");

        assertThat(new PlaceholderSecretsCheck(env).weakSettings()).isEmpty();
    }
}
