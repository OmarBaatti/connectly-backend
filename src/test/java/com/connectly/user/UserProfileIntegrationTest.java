package com.connectly.user;

import com.connectly.support.IntegrationTestBase;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UserProfileIntegrationTest extends IntegrationTestBase {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};

    @Test
    void profileCanBeUpdatedPartially() throws Exception {
        User user = createUser(Role.USER);

        mvc.perform(patch("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"  Neo \",\"username\":\"neo_one\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Neo"))
                .andExpect(jsonPath("$.username").value("neo_one"))
                .andExpect(jsonPath("$.lastName").value(user.getLastName()));
    }

    @Test
    void profileUpdateRejectsTakenUsernamesAndBlankNames() throws Exception {
        User first = createUser(Role.USER);
        User second = createUser(Role.USER);

        mvc.perform(patch("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(second))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + first.getUsername().toUpperCase() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Username already taken"));
        mvc.perform(patch("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(second))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(second))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"no spaces!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("username"));
    }

    @Test
    void changingThePasswordRequiresTheCurrentOne() throws Exception {
        User user = createUser(Role.USER);

        mvc.perform(put("/api/users/me/password").header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"WrongOne1\",\"newPassword\":\"NewPassw0rd\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Current password is incorrect"));

        mvc.perform(put("/api/users/me/password").header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"NewPassw0rd\"}"))
                .andExpect(status().isNoContent());

        login(user.getEmail(), "NewPassw0rd").andExpect(status().isOk());
        login(user.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void profileImageCanBeUploadedServedReplacedAndRemoved() throws Exception {
        User user = createUser(Role.USER);

        String first = upload(user, "avatar.png", PNG).andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value(startsWith("http://localhost:8080/files/profile/user-" + user.getId() + "-")))
                .andReturn().getResponse().getContentAsString();
        String firstUrl = JsonPath.read(first, "$.profileImageUrl");

        // Public: no token needed to view an image.
        mvc.perform(get(URI.create(firstUrl).getPath()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(PNG));

        String second = upload(user, "other.png", PNG).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String secondUrl = JsonPath.read(second, "$.profileImageUrl");
        assertThat(secondUrl).isNotEqualTo(firstUrl);
        mvc.perform(get(URI.create(firstUrl).getPath())).andExpect(status().isNotFound());
        mvc.perform(get(URI.create(secondUrl).getPath())).andExpect(status().isOk());

        mvc.perform(delete("/api/users/me/profile-image").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").doesNotExist());
        mvc.perform(get(URI.create(secondUrl).getPath())).andExpect(status().isNotFound());
    }

    @Test
    void uploadedFilesAreCheckedByContentNotByName() throws Exception {
        User user = createUser(Role.USER);

        upload(user, "totally-an-image.png", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only JPEG, PNG, GIF or WebP images are accepted"));
        mvc.perform(multipart("/api/users/me/profile-image").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/users/me/profile-image").file(new MockMultipartFile("file", "a.png", "image/png", PNG)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void publicProfileHidesPrivateFields() throws Exception {
        User target = createUser(Role.USER);
        User viewer = createUser(Role.USER);

        mvc.perform(get("/api/users/" + target.getId()).header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(target.getUsername()))
                .andExpect(jsonPath("$.firstName").value(target.getFirstName()))
                .andExpect(content().string(not(containsString(target.getEmail()))))
                .andExpect(content().string(not(containsString(target.getLastName()))))
                .andExpect(content().string(not(containsString("passwordHash"))))
                .andExpect(jsonPath("$.location").doesNotExist());

        mvc.perform(get("/api/users/999999999").header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/users/" + target.getId())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/abc").header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isBadRequest());
    }

    private ResultActions upload(User user, String filename, byte[] bytes) throws Exception {
        return mvc.perform(multipart("/api/users/me/profile-image")
                .file(new MockMultipartFile("file", filename, "image/png", bytes))
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }
}
