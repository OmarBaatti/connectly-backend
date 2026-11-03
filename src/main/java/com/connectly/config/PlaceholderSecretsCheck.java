package com.connectly.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The example file ships with placeholder secrets so the project starts without editing anything.
 * That is convenient for trying it out and dangerous anywhere else, so the app says so loudly at
 * startup. It warns instead of refusing to start, and it logs the setting's name, never its value.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PlaceholderSecretsCheck implements ApplicationRunner {

    private static final List<String> SECRET_SETTINGS = List.of(
            "app.jwt.secret", "spring.datasource.password", "app.admin.password");
    private static final Set<String> KNOWN_WEAK = Set.of("password", "postgres", "admin", "secret", "12345678", "changeme");

    private final Environment environment;

    @Override
    public void run(ApplicationArguments args) {
        for (String setting : weakSettings()) {
            log.warn("SECURITY: {} still has a placeholder or very common value. Change it before using this app for real.", setting);
        }
    }

    /** Names of the secret settings whose value looks like a placeholder; empty settings are fine. */
    List<String> weakSettings() {
        return SECRET_SETTINGS.stream().filter(this::isWeak).toList();
    }

    private boolean isWeak(String setting) {
        String value = environment.getProperty(setting);
        if (value == null || value.isBlank()) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        return lower.startsWith("change-me") || KNOWN_WEAK.contains(lower);
    }
}
