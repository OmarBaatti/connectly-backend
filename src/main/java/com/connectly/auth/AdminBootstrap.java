package com.connectly.auth;

import com.connectly.user.Role;
import com.connectly.user.User;
import com.connectly.user.UserLocation;
import com.connectly.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Creates the first admin from {@code ADMIN_EMAIL} / {@code ADMIN_PASSWORD}. Registration can
 * only ever create plain users, so this is the only way to get the first admin.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrap implements ApplicationRunner {

    private static final int MIN_PASSWORD_LENGTH = 8;

    private final AdminProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (isBlank(properties.email()) || isBlank(properties.password())) {
            log.info("ADMIN_EMAIL / ADMIN_PASSWORD not set: no admin account created");
            return;
        }
        if (properties.password().length() < MIN_PASSWORD_LENGTH) {
            log.warn("ADMIN_PASSWORD is shorter than {} characters: no admin account created", MIN_PASSWORD_LENGTH);
            return;
        }
        String email = properties.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            return;
        }
        String username = isBlank(properties.username()) ? "admin" : properties.username().trim();
        User admin = new User(email, username, passwordEncoder.encode(properties.password()), "Admin", "Connectly");
        admin.setRole(Role.ADMIN);
        admin.setLocation(new UserLocation(admin));
        userRepository.save(admin);
        log.info("Created admin account {}", email);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
