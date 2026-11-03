package com.connectly.auth;

import com.connectly.moderation.Ban;
import com.connectly.moderation.BanRepository;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Refresh tokens: a session that outlives the short access token, can be ended, and notices theft. */
class RefreshTokenIntegrationTest extends IntegrationTestBase {

    @Autowired
    RefreshTokenRepository tokens;
    @Autowired
    BanRepository bans;
    @PersistenceContext
    EntityManager em;

    User user;

    @BeforeEach
    void setUp() {
        user = createUser(Role.USER);
    }

    @Test
    void loginSetsAnHttpOnlyStrictCookieAndKeepsTheTokenOutOfTheBody() throws Exception {
        MockHttpServletResponse response = login();

        String token = cookieValue(response);
        assertThat(token).hasSize(43);
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
                .contains("HttpOnly", "SameSite=Strict", "Path=/api/auth", "Max-Age=2592000");
        assertThat(response.getContentAsString()).doesNotContain(token);
    }

    @Test
    void registrationStartsASessionToo() throws Exception {
        MockHttpServletResponse response = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@test.dev\",\"username\":\"new_user\",\"password\":\"Passw0rd1\",\"firstName\":\"N\",\"lastName\":\"U\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse();

        assertThat(cookieValue(response)).isNotBlank();
    }

    @Test
    void refreshGivesANewAccessTokenAndRotatesTheCookie() throws Exception {
        String first = cookieValue(login());

        MockHttpServletResponse response = refresh(first)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.id").value(user.getId()))
                .andReturn().getResponse();

        String second = cookieValue(response);
        assertThat(second).isNotEqualTo(first);
        String accessToken = com.jayway.jsonpath.JsonPath.read(response.getContentAsString(), "$.token");
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk());
        refresh(second).andExpect(status().isOk());
    }

    @Test
    void aTokenThatWasJustUsedIsRefusedButNotTreatedAsTheft() throws Exception {
        String first = cookieValue(login());
        String second = cookieValue(refresh(first).andExpect(status().isOk()).andReturn().getResponse());

        // Two tabs refreshing at once: the loser gets a 401, the winner's new token keeps working.
        refresh(first).andExpect(status().isUnauthorized());
        refresh(second).andExpect(status().isOk());
    }

    @Test
    void reusingAnOldTokenLaterEndsTheWholeSession() throws Exception {
        String first = cookieValue(login());
        String second = cookieValue(refresh(first).andExpect(status().isOk()).andReturn().getResponse());

        em.createNativeQuery("update refresh_tokens set revoked_at = now() - interval '1 minute' where token_hash = ?1")
                .setParameter(1, RefreshTokenService.hash(first)).executeUpdate();
        em.clear();

        refresh(first).andExpect(status().isUnauthorized());
        // The thief used the old token; now the real owner's newer token is dead too, so both must log in again.
        refresh(second).andExpect(status().isUnauthorized());
    }

    @Test
    void missingUnknownAndExpiredTokensAllGetTheSameAnswerAndClearTheCookie() throws Exception {
        String valid = cookieValue(login());
        em.createNativeQuery("update refresh_tokens set expires_at = now() - interval '1 day' where token_hash = ?1")
                .setParameter(1, RefreshTokenService.hash(valid)).executeUpdate();
        em.clear();

        mvc.perform(post("/api/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Session expired. Please log in again."));
        for (String bad : new String[]{"not-a-real-token", valid, " "}) {
            MockHttpServletResponse response = refresh(bad)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Session expired. Please log in again."))
                    .andReturn().getResponse();
            assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        }
    }

    @Test
    void logoutEndsTheSessionAndClearsTheCookieEvenWithoutAnAccessToken() throws Exception {
        String token = cookieValue(login());

        MockHttpServletResponse response = mvc.perform(post("/api/auth/logout").cookie(new Cookie(RefreshCookie.NAME, token)))
                .andExpect(status().isNoContent())
                .andReturn().getResponse();

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        refresh(token).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout")).andExpect(status().isNoContent());
    }

    @Test
    void aBannedUserCannotRefresh() throws Exception {
        String token = cookieValue(login());
        bans.saveAndFlush(new Ban(user, createUser(Role.ADMIN), "test"));

        refresh(token)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("This account is banned"));
        // The ban also ended the session, so lifting it does not bring an old cookie back to life.
        bans.findByUserIdAndLiftedAtIsNull(user.getId()).forEach(ban -> ban.setLiftedAt(java.time.Instant.now()));
        bans.flush();
        refresh(token).andExpect(status().isUnauthorized());
    }

    @Test
    void changingThePasswordEndsEverySession() throws Exception {
        String token = cookieValue(login());

        call(user, put("/api/users/me/password"),
                "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"NewPassw0rd1\"}")
                .andExpect(status().isNoContent());

        refresh(token).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyAHashOfTheTokenIsStored() throws Exception {
        String token = cookieValue(login());

        assertThat(tokens.findAll()).isNotEmpty()
                .allSatisfy(stored -> assertThat(stored.getTokenHash()).hasSize(64).isNotEqualTo(token));
        assertThat(tokens.findByTokenHash(RefreshTokenService.hash(token))).isPresent();
    }

    @Test
    void errorsNeverEchoTheTokenBack() throws Exception {
        refresh("secret-looking-value")
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(not(containsString("secret-looking-value"))));
    }

    // --- helpers -------------------------------------------------------------------------

    private MockHttpServletResponse login() throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse();
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/auth/refresh").cookie(new Cookie(RefreshCookie.NAME, token)));
    }

    private String cookieValue(MockHttpServletResponse response) {
        Cookie cookie = response.getCookie(RefreshCookie.NAME);
        assertThat(cookie).as("refresh cookie").isNotNull();
        return cookie.getValue();
    }
}
