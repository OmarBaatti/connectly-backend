package com.connectly.auth;

import com.connectly.common.ApiException;
import com.connectly.common.AuditLog;
import com.connectly.common.ForbiddenException;
import com.connectly.common.UnauthorizedException;
import com.connectly.moderation.BanRepository;
import com.connectly.security.JwtProperties;
import com.connectly.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Long-lived, revocable sessions behind the short access token. A refresh token is random, opaque
 * and stored only as a hash. Each use rotates it: the old token dies and a new one in the same
 * family is issued. Using a dead token again looks like a stolen copy, so the whole family is ended.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    /** Two tabs may refresh at the same moment; a token used up this recently is not treated as stolen. */
    static final Duration REUSE_GRACE = Duration.ofSeconds(10);

    private final RefreshTokenRepository tokens;
    private final BanRepository bans;
    private final JwtProperties properties;
    private final SecureRandom random = new SecureRandom();

    public record Rotation(User user, String token) {
    }

    /** Starts a new session chain for a user who just logged in or registered. Returns the raw token. */
    @Transactional
    public String issue(User user) {
        return create(user, UUID.randomUUID().toString());
    }

    /**
     * Exchanges a refresh token for a new one. Every failure looks the same to the caller, so a token
     * cannot be probed. The no-rollback rule keeps the revocation when the call ends with an error.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Rotation rotate(String rawToken) {
        RefreshToken current = tokens.findByTokenHash(hash(rawToken)).orElseThrow(RefreshTokenService::invalid);
        Instant now = Instant.now();
        User user = current.getUser();

        if (current.getRevokedAt() != null) {
            if (current.getRevokedAt().isBefore(now.minus(REUSE_GRACE))) {
                tokens.revokeFamily(current.getFamilyId(), now);
                AuditLog.warn("REFRESH_REUSE", "user", user.getId());
            }
            throw invalid();
        }
        if (current.getExpiresAt().isBefore(now)) {
            throw invalid();
        }
        if (bans.existsByUserIdAndLiftedAtIsNull(user.getId())) {
            tokens.revokeFamily(current.getFamilyId(), now);
            AuditLog.warn("REFRESH_BANNED", "user", user.getId());
            throw new ForbiddenException("This account is banned");
        }

        current.setRevokedAt(now);
        return new Rotation(user, create(user, current.getFamilyId()));
    }

    /** Ends the session the token belongs to (logout). Unknown tokens are ignored. */
    @Transactional
    public void revoke(String rawToken) {
        tokens.findByTokenHash(hash(rawToken)).ifPresent(token -> {
            tokens.revokeFamily(token.getFamilyId(), Instant.now());
            AuditLog.info("LOGOUT", "user", token.getUser().getId());
        });
    }

    /** Ends every session of a user, for example after a password change. */
    @Transactional
    public void revokeAll(Long userId) {
        int ended = tokens.revokeAllOfUser(userId, Instant.now());
        if (ended > 0) {
            AuditLog.info("SESSIONS_ENDED", "user", userId, "count", ended);
        }
    }

    private String create(User user, String familyId) {
        Instant now = Instant.now();
        tokens.deleteExpiredOfUser(user.getId(), now);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(user, hash(raw), familyId, now.plus(Duration.ofDays(properties.refreshDays()))));
        return raw;
    }

    static String hash(String rawToken) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static UnauthorizedException invalid() {
        return new UnauthorizedException("Session expired. Please log in again.");
    }
}
