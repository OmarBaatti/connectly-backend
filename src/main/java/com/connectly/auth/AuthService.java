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
    private final RefreshTokenService refreshTokens;

    @Transactional
    public AuthSession register(RegisterRequest request) {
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
        return startSession(user);
    }

    @Transactional
    public AuthSession login(LoginRequest request) {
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
        return startSession(user);
    }

    /** Swaps a valid refresh token for a new access token and a new refresh token. */
    @Transactional
    public AuthSession refresh(String refreshToken) {
        RefreshTokenService.Rotation rotation = refreshTokens.rotate(refreshToken);
        return new AuthSession(toResponse(rotation.user()), rotation.token());
    }

    public void logout(String refreshToken) {
        refreshTokens.revoke(refreshToken);
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(Long userId) {
        return userRepository.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private AuthSession startSession(User user) {
        return new AuthSession(toResponse(user), refreshTokens.issue(user));
    }

    private AuthResponse toResponse(User user) {
        return new AuthResponse(jwtService.generateToken(user), "Bearer", jwtService.lifetimeSeconds(),
                UserResponse.from(user));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
