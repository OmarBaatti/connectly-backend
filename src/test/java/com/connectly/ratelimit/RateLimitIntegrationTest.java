package com.connectly.ratelimit;

import com.connectly.auth.AuthService;
import com.connectly.auth.RegisterRequest;
import com.connectly.chat.ChatRoom;
import com.connectly.chat.ChatRoomRepository;
import com.connectly.chat.GlobalChatRoom;
import com.connectly.security.JwtService;
import com.connectly.user.User;
import com.connectly.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Rate limiting switched on. The limiter keeps its counters for the whole run, so every test
 * uses its own client address and its own users to stay independent of the others.
 */
@SpringBootTest(properties = {"app.seed.enabled=false", "app.rate-limit.enabled=true"})
@AutoConfigureMockMvc
@Transactional
class RateLimitIntegrationTest {

    private static final String PASSWORD = "Passw0rdTest";
    private static final AtomicInteger NEXT = new AtomicInteger(1);

    @Autowired
    MockMvc mvc;
    @Autowired
    AuthService authService;
    @Autowired
    JwtService jwtService;
    @Autowired
    UserRepository userRepository;
    @Autowired
    ChatRoomRepository roomRepository;

    String address;

    @BeforeEach
    void pickAnAddressNobodyElseUses() {
        address = "10.9." + NEXT.getAndIncrement() + ".1";
    }

    @Test
    void tooManyLoginsFromOneAddressAreRefusedWithRetryAfter() throws Exception {
        for (int i = 0; i < 10; i++) {
            login("nobody" + i + "@rl.dev", "WrongPass1", address).andExpect(status().isUnauthorized());
        }

        login("nobody11@rl.dev", "WrongPass1", address)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.message").value(containsString("Too many requests")))
                .andExpect(jsonPath("$.path").value("/api/auth/login"));
        // Another address is not affected.
        login("nobody12@rl.dev", "WrongPass1", address + "9").andExpect(status().isUnauthorized());
    }

    @Test
    void aForgedForwardedForHeaderDoesNotBuyMoreAttempts() throws Exception {
        for (int i = 0; i < 10; i++) {
            mvc.perform(withAddress(post("/api/auth/login"), address)
                            .header("X-Forwarded-For", "198.51.100." + i)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"fwd" + i + "@rl.dev\",\"password\":\"WrongPass1\"}"))
                    .andExpect(status().isUnauthorized());
        }

        mvc.perform(withAddress(post("/api/auth/login"), address)
                        .header("X-Forwarded-For", "198.51.100.200")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"fwd99@rl.dev\",\"password\":\"WrongPass1\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void registrationsAreLimitedPerAddress() throws Exception {
        for (int i = 0; i < 10; i++) {
            mvc.perform(withAddress(post("/api/auth/register"), address)
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
        }

        mvc.perform(withAddress(post("/api/auth/register"), address)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void fiveWrongPasswordsLockTheAccountEvenAgainstTheRightPassword() throws Exception {
        User victim = register("victim");
        for (int i = 0; i < 5; i++) {
            login(victim.getEmail(), "WrongPass1", address + i).andExpect(status().isUnauthorized());
        }

        login(victim.getEmail(), PASSWORD, address + "x")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.message").value(containsString("Too many failed login attempts")));

        // Someone else's account is untouched.
        User other = register("bystander");
        login(other.getEmail(), PASSWORD, address + "y").andExpect(status().isOk());
    }

    @Test
    void aSuccessfulLoginClearsTheFailureCount() throws Exception {
        User user = register("forgetful");
        for (int i = 0; i < 4; i++) {
            login(user.getEmail(), "WrongPass1", address + i).andExpect(status().isUnauthorized());
        }
        login(user.getEmail(), PASSWORD, address + "ok").andExpect(status().isOk());

        // The count started again, so four more mistakes are still fine.
        for (int i = 0; i < 4; i++) {
            login(user.getEmail(), "WrongPass1", address + "again" + i).andExpect(status().isUnauthorized());
        }
        login(user.getEmail(), PASSWORD, address + "last").andExpect(status().isOk());
    }

    @Test
    void floodingChatsIsStoppedPerUserNotForEveryone() throws Exception {
        ChatRoom room = roomRepository.save(new GlobalChatRoom("Rate limit room"));
        User flooder = register("flooder");
        User calm = register("calm");

        for (int i = 0; i < 30; i++) {
            message(flooder, room, "m" + i).andExpect(status().isCreated());
        }

        message(flooder, room, "one too many")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        message(calm, room, "still fine").andExpect(status().isCreated());
    }

    @Test
    void graphqlMutationsShareTheChatLimitWithRestSoItIsNotABackDoor() throws Exception {
        ChatRoom room = roomRepository.save(new GlobalChatRoom("Rate limit graphql room"));
        User user = register("graph");
        for (int i = 0; i < 30; i++) {
            message(user, room, "rest " + i).andExpect(status().isCreated());
        }

        String body = """
                {"query":"mutation { postMessage(input: {roomId: %d, content: \\"via graphql\\"}) { id } }"}"""
                .formatted(room.getId());
        mvc.perform(withAddress(post("/graphql"), address)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateToken(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].extensions.code").value("TOO_MANY_REQUESTS"))
                .andExpect(jsonPath("$.errors[0].extensions.retryAfterSeconds").isNumber())
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void preflightRequestsAreNeverCounted() throws Exception {
        for (int i = 0; i < 15; i++) {
            mvc.perform(withAddress(options("/api/auth/login"), address)
                            .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                    .andExpect(status().isOk());
        }
        login("after@rl.dev", "WrongPass1", address).andExpect(status().isUnauthorized());
    }

    // --- helpers -------------------------------------------------------------------------

    private User register(String prefix) {
        int n = NEXT.getAndIncrement();
        String email = prefix + n + "@rl.dev";
        authService.register(new RegisterRequest(email, prefix + "_" + n, PASSWORD, "Rate", "Limit"));
        return userRepository.findByEmail(email).orElseThrow();
    }

    private ResultActions login(String email, String password, String fromAddress) throws Exception {
        return mvc.perform(withAddress(post("/api/auth/login"), fromAddress)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private ResultActions message(User user, ChatRoom room, String text) throws Exception {
        return mvc.perform(withAddress(post("/api/rooms/" + room.getId() + "/messages"), address)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateToken(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + text + "\"}"));
    }

    private MockHttpServletRequestBuilder withAddress(MockHttpServletRequestBuilder builder, String remoteAddress) {
        return builder.with(request -> {
            request.setRemoteAddr(remoteAddress);
            return request;
        });
    }
}
