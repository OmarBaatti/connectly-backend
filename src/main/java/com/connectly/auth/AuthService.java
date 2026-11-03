package com.connectly.auth;

import com.connectly.common.AuditLog;
import com.connectly.common.ConflictException;
import com.connectly.common.ForbiddenException;
import com.connectly.common.NotFoundException;
import com.connectly.common.UnauthorizedException;
import com.connectly.moderation.BanRepository;
import com.connectly.ratelimit.LoginAttemptTracker;
import com.connectly.security.JwtService;
import com.connectly.user.User;
import com.connectly.user.UserLocation;
import com.connectly.user.UserRepository;
import com.connectly.user.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final BanRepository banRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptTracker loginAttempts;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email already registered");
        }
        if (userRepository.existsByUsernameIgnoreCase(request.username())) {
            throw new ConflictException("Username already taken");
        }
        User user = new User(email, request.username(), passwordEncoder.encode(request.password()),
                request.firstName().trim(), request.lastName().trim());
        // New users start anonymous: nothing about their location is visible until they choose.
        user.setLocation(new UserLocation(user));
        userRepository.save(user);
        AuditLog.info("REGISTERED", "user", user.getId());
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        loginAttempts.ensureNotBlocked(email);
        User user = userRepository.findByEmail(email)
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                // Same message for unknown email and wrong password, so emails cannot be probed.
                .orElseThrow(() -> {
                    loginAttempts.recordFailure(email);
                    AuditLog.warn("LOGIN_FAILED", "email", email);
                    return new UnauthorizedException("Invalid email or password");
                });
        loginAttempts.clear(email);
        if (banRepository.existsByUserIdAndLiftedAtIsNull(user.getId())) {
            AuditLog.warn("LOGIN_BANNED", "user", user.getId());
            throw new ForbiddenException("This account is banned");
        }
        AuditLog.info("LOGIN", "user", user.getId());
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(Long userId) {
        return userRepository.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private AuthResponse toResponse(User user) {
        return new AuthResponse(jwtService.generateToken(user), "Bearer", jwtService.lifetimeSeconds(),
                UserResponse.from(user));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
