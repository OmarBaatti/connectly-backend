package com.connectly.support;

import com.connectly.auth.AuthService;
import com.connectly.auth.RegisterRequest;
import com.connectly.security.JwtService;
import com.connectly.user.Role;
import com.connectly.user.User;
import com.connectly.user.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Shared setup for tests that go through the whole stack: real database, MockMvc, and a
 * rollback after every test. Images are written under {@code target/} instead of {@code uploads/}.
 */
@SpringBootTest(properties = {"app.seed.enabled=false", "app.storage.local-dir=target/test-uploads"})
@AutoConfigureMockMvc
@Transactional
public abstract class IntegrationTestBase {

    public static final String PASSWORD = "Passw0rdTest";

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected AuthService authService;
    @Autowired
    protected JwtService jwtService;
    @Autowired
    protected UserRepository userRepository;

    protected User createUser(Role role) {
        int n = COUNTER.incrementAndGet();
        authService.register(new RegisterRequest("it" + n + "@test.dev", "it_user_" + n, PASSWORD, "First" + n, "Last" + n));
        User user = userRepository.findByEmail("it" + n + "@test.dev").orElseThrow();
        user.setRole(role);
        return userRepository.saveAndFlush(user);
    }

    protected String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user);
    }
}
