package com.connectly.security;

import com.connectly.chat.ChatRoom;
import com.connectly.chat.ChatRoomRepository;
import com.connectly.chat.GlobalChatRoom;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What happens with hostile or broken input: a clean 4xx in the usual JSON shape, never a 500 or a stack trace. */
class RequestGuardIntegrationTest extends IntegrationTestBase {

    @Autowired
    ChatRoomRepository roomRepository;

    User user;
    ChatRoom room;

    @BeforeEach
    void setUp() {
        user = createUser(Role.USER);
        room = roomRepository.save(new GlobalChatRoom("Guard test room"));
    }

    @Test
    void aBrokenPercentEscapeIsABadRequestNotAServerError() throws Exception {
        for (String query : new String[]{"q=%", "q=%zz", "q=abc%4", "q=%%%", "page=1&size=%G1"}) {
            mvc.perform(get("/api/rooms?" + query).header(HttpHeaders.AUTHORIZATION, bearer(user)).with(raw(query)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").value("Malformed request URL"))
                    .andExpect(content().string(not(containsString("Exception"))));
        }
    }

    @Test
    void theInternalErrorPageIsNotReachableDirectly() throws Exception {
        mvc.perform(get("/error"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Resource not found"));
    }

    @Test
    void anEncodedNulInTheQueryIsRefused() throws Exception {
        mvc.perform(get("/api/rooms").header(HttpHeaders.AUTHORIZATION, bearer(user)).with(raw("q=a%00b")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void wellFormedEscapesStillWork() throws Exception {
        call(user, get("/api/rooms").param("q", "café 100%")).andExpect(status().isOk());
        mvc.perform(get("/api/rooms").header(HttpHeaders.AUTHORIZATION, bearer(user)).with(raw("q=caf%C3%A9%20%25")))
                .andExpect(status().isOk());
    }

    @Test
    void aBodyOverOneMegabyteIsRefusedBeforeItIsRead() throws Exception {
        String huge = "{\"content\":\"" + "x".repeat(1_100_000) + "\"}";

        call(user, post("/api/rooms/" + room.getId() + "/messages"), huge)
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.status").value(413))
                .andExpect(jsonPath("$.message").value("Request body is too large (maximum 1 MB)"));
    }

    @Test
    void aBodyWithoutADeclaredLengthIsRefused() throws Exception {
        // Chunked transfer: the length is not known up front, so the size limit could not be enforced.
        mvc.perform(post("/api/rooms/" + room.getId() + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .header(HttpHeaders.TRANSFER_ENCODING, "chunked")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isLengthRequired())
                .andExpect(jsonPath("$.status").value(411));
    }

    @Test
    void ordinaryRequestsAndBodylessPostsAreUntouched() throws Exception {
        call(user, post("/api/rooms/" + room.getId() + "/messages"), "{\"content\":\"hello\"}").andExpect(status().isCreated());
        // POST without a body (and no length) must not be mistaken for chunked encoding.
        User moderator = createUser(Role.MODERATOR);
        call(moderator, post("/api/moderation/users/" + user.getId() + "/ban")).andExpect(status().isCreated());
    }

    @Test
    void uploadsKeepTheirOwnLimitAndAreNotCaughtByTheBodyRule() throws Exception {
        byte[] png = new byte[1_200_000];                      // over the 1 MB JSON limit, under the 5 MB upload limit
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(signature, 0, png, 0, signature.length);

        mvc.perform(multipart("/api/users/me/profile-image")
                        .file(new MockMultipartFile("file", "a.png", "image/png", png))
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk());
    }

    @Test
    void controlCharactersInTextFieldsAreABadRequestNotAConflict() throws Exception {
        String url = "/api/rooms/" + room.getId() + "/messages";
        // NUL cannot be stored by PostgreSQL; it used to surface as a confusing 409.
        call(user, post(url), "{\"content\":\"a\\u0000b\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("content"))
                .andExpect(jsonPath("$.violations[0].message").value("contains characters that are not allowed"));
        call(user, post(url), "{\"content\":\"evil\\u202etxt\"}").andExpect(status().isBadRequest());
        call(user, post(url), "{\"content\":\"line one\\nline two\\ttabbed\"}").andExpect(status().isCreated());

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nul@test.dev\",\"username\":\"nul_user\",\"password\":\"Passw0rd1\",\"firstName\":\"A\\u0000\",\"lastName\":\"B\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("firstName"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a\\u0000b@test.dev\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest());
        call(user, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/users/me"), "{\"firstName\":\"line\\nbreak\"}")
                .andExpect(status().isBadRequest());
        call(user, post(url + "/1/reports"), "{\"reason\":\"bell\\u0007\"}").andExpect(status().isBadRequest());
    }

    // --- helpers -------------------------------------------------------------------------

    /** MockMvc normally encodes the URL itself; this keeps the query string exactly as given. */
    private org.springframework.test.web.servlet.request.RequestPostProcessor raw(String query) {
        return request -> {
            ((MockHttpServletRequest) request).setQueryString(query);
            return request;
        };
    }
}
