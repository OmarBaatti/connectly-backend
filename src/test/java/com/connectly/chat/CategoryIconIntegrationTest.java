package com.connectly.chat;

import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A subject's icon: an emoji by default, an uploaded image when an admin sets one. */
class CategoryIconIntegrationTest extends IntegrationTestBase {

    private static final Path FOLDER = Path.of("target/test-uploads/category");

    User admin;
    User user;

    @BeforeEach
    void setUp() {
        admin = createUser(Role.ADMIN);
        user = createUser(Role.USER);
    }

    private static MockMultipartFile png(String name) {
        byte[] bytes = new byte[2048];
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(signature, 0, bytes, 0, signature.length);
        return new MockMultipartFile("file", name, "image/png", bytes);
    }

    private ResultActions create(String name, String emoji) throws Exception {
        String body = "{\"name\":\"" + name + "\"" + (emoji == null ? "" : ",\"emoji\":\"" + emoji + "\"") + "}";
        return call(admin, post("/api/admin/categories"), body);
    }

    private ResultActions upload(User actor, long id, MockMultipartFile file) throws Exception {
        return mvc.perform(multipart("/api/admin/categories/" + id + "/image").file(file)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor)));
    }

    private static long filesOf(long id) throws IOException {
        if (!Files.exists(FOLDER)) {
            return 0;
        }
        try (Stream<Path> files = Files.list(FOLDER)) {
            return files.filter(f -> f.getFileName().toString().startsWith("category-" + id + "-")).count();
        }
    }

    @Test
    void aSubjectCanBeCreatedWithAnEmojiAndEveryoneSeesIt() throws Exception {
        create("ZZIcon Chess", "♟️").andExpect(status().isCreated())
                .andExpect(jsonPath("$.emoji").value("♟️"))
                .andExpect(jsonPath("$.imageUrl").value(nullValue()));

        call(user, get("/api/categories")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='ZZIcon Chess')].emoji").value(hasItem("♟️")));
    }

    @Test
    void theEmojiIsOptionalAndLimited() throws Exception {
        create("ZZIcon Plain", null).andExpect(status().isCreated()).andExpect(jsonPath("$.emoji").value(nullValue()));
        create("ZZIcon Long", "x".repeat(17)).andExpect(status().isBadRequest());
        create("ZZIcon Control", "a\\u0000b").andExpect(status().isBadRequest());
    }

    @Test
    void anAdminUploadsAnImageThatReplacesTheEmojiInTheResponse() throws Exception {
        long id = Long.parseLong(read(create("ZZIcon Photo", "📷"), "$.id"));

        upload(admin, id, png("icon.png")).andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(containsString("/files/category/category-" + id + "-")))
                .andExpect(jsonPath("$.emoji").value("📷"))
                .andExpect(jsonPath("$.roomId").isNumber());
        assertThat(filesOf(id)).isEqualTo(1);

        call(user, get("/api/categories")).andExpect(jsonPath("$[?(@.id==" + id + ")].imageUrl").value(hasItem(containsString("/files/category/"))));
    }

    @Test
    void uploadingAgainReplacesTheOldFile() throws Exception {
        long id = Long.parseLong(read(create("ZZIcon Twice", null), "$.id"));

        upload(admin, id, png("a.png")).andExpect(status().isOk());
        upload(admin, id, png("b.png")).andExpect(status().isOk());

        assertThat(filesOf(id)).isEqualTo(1);
    }

    @Test
    void removingTheImageGoesBackToTheEmojiAndDeletesTheFile() throws Exception {
        long id = Long.parseLong(read(create("ZZIcon Remove", "🎨"), "$.id"));
        upload(admin, id, png("a.png")).andExpect(status().isOk());

        call(admin, delete("/api/admin/categories/" + id + "/image")).andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(nullValue()))
                .andExpect(jsonPath("$.emoji").value("🎨"));

        assertThat(filesOf(id)).isZero();
    }

    @Test
    void deletingTheSubjectDeletesItsImage() throws Exception {
        long id = Long.parseLong(read(create("ZZIcon Gone", null), "$.id"));
        upload(admin, id, png("a.png")).andExpect(status().isOk());

        call(admin, delete("/api/admin/categories/" + id)).andExpect(status().isNoContent());

        assertThat(filesOf(id)).isZero();
    }

    @Test
    void onlyAnImageIsAcceptedAndOnlyByAnAdmin() throws Exception {
        long id = Long.parseLong(read(create("ZZIcon Rules", null), "$.id"));

        upload(admin, id, new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes())).andExpect(status().is4xxClientError());
        upload(admin, id, new MockMultipartFile("file", "icon.svg", "image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes())).andExpect(status().is4xxClientError());
        upload(user, id, png("a.png")).andExpect(status().isForbidden());
        upload(admin, 999_999_999L, png("a.png")).andExpect(status().isNotFound());
        assertThat(filesOf(id)).isZero();
    }

    @Test
    void anEditKeepsOrClearsTheEmojiAsSent() throws Exception {
        long id = Long.parseLong(read(create("ZZIcon Edit", "🎵"), "$.id"));

        call(admin, put("/api/admin/categories/" + id), "{\"name\":\"ZZIcon Edit\",\"emoji\":\"🎶\"}")
                .andExpect(jsonPath("$.emoji").value("🎶"));
        call(admin, put("/api/admin/categories/" + id), "{\"name\":\"ZZIcon Edit\"}")
                .andExpect(jsonPath("$.emoji").value(nullValue()));
    }

    @Test
    void aSubjectImageAndAProfilePictureNeverShareAFolderOrName() throws Exception {
        long id = Long.parseLong(read(create("ZZIcon Apart", null), "$.id"));
        upload(admin, id, png("a.png")).andExpect(status().isOk());

        mvc.perform(multipart("/api/users/me/profile-image").file(png("me.png")).header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value(containsString("/files/profile/user-" + user.getId() + "-")));

        assertThat(filesOf(id)).isEqualTo(1);
        assertThat(MediaType.IMAGE_PNG).isNotNull();
    }
}
