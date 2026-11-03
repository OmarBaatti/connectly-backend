package com.connectly.security;

import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-that-is-long-enough-for-hs256";

    private final User user = userWithId(42L);

    @Test
    void aFreshTokenGivesBackTheUserId() {
        JwtService service = new JwtService(new JwtProperties(SECRET, 60, 30, false));

        assertThat(service.parseUserId(service.generateToken(user))).contains(42L);
    }

    @Test
    void anExpiredTokenIsRejected() {
        JwtService service = new JwtService(new JwtProperties(SECRET, -1, 30, false));

        assertThat(service.parseUserId(service.generateToken(user))).isEmpty();
    }

    @Test
    void aTokenSignedWithAnotherSecretIsRejected() {
        JwtService other = new JwtService(new JwtProperties("another-secret-that-is-also-long-enough-1234", 60, 30, false));
        JwtService service = new JwtService(new JwtProperties(SECRET, 60, 30, false));

        assertThat(service.parseUserId(other.generateToken(user))).isEmpty();
    }

    @Test
    void aTamperedOrGarbageTokenIsRejected() {
        JwtService service = new JwtService(new JwtProperties(SECRET, 60, 30, false));
        String token = service.generateToken(user);

        assertThat(service.parseUserId(token.substring(0, token.length() - 2) + "xx")).isEmpty();
        assertThat(service.parseUserId("garbage")).isEmpty();
        assertThat(service.parseUserId("")).isEmpty();
    }

    private static User userWithId(Long id) {
        User user = new User("u@test.dev", "u_test", "hash", "U", "T");
        user.setRole(Role.USER);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
