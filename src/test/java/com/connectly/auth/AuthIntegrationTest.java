package com.connectly.auth;

import com.connectly.moderation.Ban;
import com.connectly.moderation.BanRepository;
import com.connectly.security.JwtService;
import com.connectly.user.Role;
import com.connectly.user.User;
import com.connectly.user.UserLocationRepository;
import com.connectly.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.seed.enabled=false", "app.rate-limit.enabled=false"})
@AutoConfigureMockMvc
@Transactional
class AuthIntegrationTest {

    private static final String PASSWORD = "Passw0rdTest";

    @Autowired
    MockMvc mvc;
    @Autowired
    AuthService authService;
    @Autowired
    JwtService jwtService;
    @Autowired
    UserRepository userRepository;
    @Autowired
    UserLocationRepository userLocationRepository;
    @Autowired
    BanRepository banRepository;

    @Test
    void registerCreatesAPlainUserWithAnAnonymousLocationAndHidesTheHash() throws Exception {
        ResultActions result = register("Alice@Test.dev", "alice_t", PASSWORD)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("alice@test.dev"))
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andExpect(content().string(not(containsString("passwordHash"))))
                .andExpect(content().string(not(containsString(PASSWORD))));

        Long id = ((Number) JsonPath.read(body(result), "$.user.id")).longValue();
        assertThat(userLocationRepository.findByUserId(id)).hasValueSatisfying(location -> {
            assertThat(location.getMode().name()).isEqualTo("ANONYMOUS");
            assertThat(location.getRealLatitude()).isNull();
        });
        assertThat(userRepository.findById(id).orElseThrow().getPasswordHash()).startsWith("$2");
    }

    @Test
    void registerRejectsDuplicateEmailAndUsername() throws Exception {
        register("dup@test.dev", "dup_user", PASSWORD).andExpect(status().isCreated());

        register("DUP@test.dev", "other_name", PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Email already registered"));
        register("other@test.dev", "DUP_USER", PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Username already taken"));
    }

    @Test
    void registerValidatesEveryField() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","username":"a","password":"short","firstName":"","lastName":"X"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.violations[*].field").value(hasItems("email", "username", "password", "firstName")))
                .andExpect(jsonPath("$.violations[?(@.field=='email')].message").value("must be a well-formed email address"));
    }

    @Test
    void malformedJsonGivesAStructuredBadRequest() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/auth/login"));
    }

    @Test
    void loginReturnsATokenThatOpensProtectedEndpoints() throws Exception {
        authService.register(new RegisterRequest("bob@test.dev", "bob_t", PASSWORD, "Bob", "B"));

        String token = JsonPath.read(body(login("bob@test.dev", PASSWORD).andExpect(status().isOk())), "$.token");

        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("bob_t"));
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
        authService.register(new RegisterRequest("carl@test.dev", "carl_t", PASSWORD, "Carl", "C"));

        login("carl@test.dev", "WrongPass1")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
        login("nobody@test.dev", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void protectedEndpointsRejectMissingAndInvalidTokens() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required"));
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminAreaIsForbiddenToUsersAndOpenToAdmins() throws Exception {
        User user = save("plain@test.dev", "plain_t", Role.USER);
        User admin = save("boss@test.dev", "boss_t", Role.ADMIN);

        mvc.perform(get("/api/admin/anything").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You do not have permission to do this"));
        // Allowed through security; there is just no such endpoint yet.
        mvc.perform(get("/api/admin/anything").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void aRoleChangeAppliesToTokensAlreadyIssued() throws Exception {
        User user = save("promo@test.dev", "promo_t", Role.USER);
        String header = bearer(user);
        mvc.perform(get("/api/admin/anything").header(HttpHeaders.AUTHORIZATION, header))
                .andExpect(status().isForbidden());

        user.setRole(Role.ADMIN);
        userRepository.saveAndFlush(user);

        mvc.perform(get("/api/admin/anything").header(HttpHeaders.AUTHORIZATION, header))
                .andExpect(status().isNotFound());
    }

    @Test
    void bannedUsersCannotLoginAndTheirTokensStopWorking() throws Exception {
        User moderator = save("mod@test.dev", "mod_t", Role.MODERATOR);
        User target = save("bad@test.dev", "bad_t", Role.USER);
        String header = bearer(target);
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, header)).andExpect(status().isOk());

        banRepository.saveAndFlush(new Ban(target, moderator, "spam"));

        login("bad@test.dev", PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("This account is banned"));
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, header))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unknownPathsReturnTheStandardErrorBody() throws Exception {
        User user = save("lost@test.dev", "lost_t", Role.USER);

        mvc.perform(get("/api/nothing-here").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.path").value("/api/nothing-here"));
    }

    private ResultActions register(String email, String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","username":"%s","password":"%s","firstName":"Test","lastName":"User"}
                        """.formatted(email, username, password)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, password)));
    }

    private User save(String email, String username, Role role) {
        authService.register(new RegisterRequest(email, username, PASSWORD, "Test", "User"));
        User user = userRepository.findByEmail(email).orElseThrow();
        user.setRole(role);
        return userRepository.saveAndFlush(user);
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user);
    }

    private String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
