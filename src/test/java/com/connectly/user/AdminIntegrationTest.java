package com.connectly.user;

import com.connectly.chat.ChatRoomRepository;
import com.connectly.support.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminIntegrationTest extends IntegrationTestBase {

    @Autowired
    ChatRoomRepository roomRepository;
    @Autowired
    jakarta.persistence.EntityManager entityManager;

    User admin, moderator, user;

    @BeforeEach
    void setUp() {
        admin = createUser(Role.ADMIN);
        moderator = createUser(Role.MODERATOR);
        user = createUser(Role.USER);
    }

    @Test
    void adminsChangeRolesAndTheChangeAppliesToTokensAlreadyIssued() throws Exception {
        call(user, get("/api/moderation/users")).andExpect(status().isForbidden());

        call(admin, patch("/api/admin/users/" + user.getId() + "/role"), "{\"role\":\"MODERATOR\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MODERATOR"));

        call(user, get("/api/moderation/users")).andExpect(status().isOk());
        call(user, get("/api/admin/anything")).andExpect(status().isForbidden());

        call(admin, patch("/api/admin/users/" + user.getId() + "/role"), "{\"role\":\"USER\"}").andExpect(status().isOk());
        call(user, get("/api/moderation/users")).andExpect(status().isForbidden());
    }

    @Test
    void roleChangesAreRestrictedAndValidated() throws Exception {
        call(moderator, patch("/api/admin/users/" + user.getId() + "/role"), "{\"role\":\"ADMIN\"}").andExpect(status().isForbidden());
        call(user, patch("/api/admin/users/" + user.getId() + "/role"), "{\"role\":\"ADMIN\"}").andExpect(status().isForbidden());
        call(admin, patch("/api/admin/users/" + admin.getId() + "/role"), "{\"role\":\"USER\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("You cannot change your own role"));
        call(admin, patch("/api/admin/users/999999999/role"), "{\"role\":\"USER\"}").andExpect(status().isNotFound());
        call(admin, patch("/api/admin/users/" + user.getId() + "/role"), "{\"role\":\"KING\"}").andExpect(status().isBadRequest());
        call(admin, patch("/api/admin/users/" + user.getId() + "/role"), "{}").andExpect(status().isBadRequest());
    }

    @Test
    void newCategoriesComeWithTheirChatRoomAndAppearEverywhere() throws Exception {
        ResultActions created = category(admin, "ZZAdmin Chess", "Openings and endgames").andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("ZZAdmin Chess"))
                .andExpect(jsonPath("$.roomId").isNumber());
        String roomId = read(created, "$.roomId");

        call(user, get("/api/categories")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name").value(hasItem("ZZAdmin Chess")));
        call(user, get("/api/rooms/" + roomId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("INTEREST"))
                .andExpect(jsonPath("$.name").value("ZZAdmin Chess"))
                .andExpect(jsonPath("$.categoryName").value("ZZAdmin Chess"));
        call(user, get("/api/rooms").param("type", "INTEREST").param("q", "ZZAdmin"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void categoryNamesAreUniqueIgnoringCaseAndValidated() throws Exception {
        category(admin, "ZZAdmin Dup", null).andExpect(status().isCreated());

        category(admin, "zzadmin dup", null).andExpect(status().isConflict());
        category(admin, "x", null).andExpect(status().isBadRequest());
        category(admin, "   ", null).andExpect(status().isBadRequest());
        category(admin, "ZZAdmin " + "n".repeat(50), null).andExpect(status().isBadRequest());
        category(moderator, "ZZAdmin Nope", null).andExpect(status().isForbidden());
        category(user, "ZZAdmin Nope", null).andExpect(status().isForbidden());
    }

    @Test
    void renamingACategoryRenamesItsRoomToo() throws Exception {
        ResultActions created = category(admin, "ZZAdmin Old", "d");
        String id = read(created, "$.id");
        String roomId = read(created, "$.roomId");

        call(admin, put("/api/admin/categories/" + id), "{\"name\":\"ZZAdmin New\",\"description\":\"changed\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ZZAdmin New"))
                .andExpect(jsonPath("$.description").value("changed"))
                .andExpect(jsonPath("$.roomId").value(Integer.parseInt(roomId)));
        flush();
        call(user, get("/api/rooms/" + roomId)).andExpect(jsonPath("$.name").value("ZZAdmin New"));

        category(admin, "ZZAdmin Other", null).andExpect(status().isCreated());
        call(admin, put("/api/admin/categories/" + id), "{\"name\":\"zzadmin other\"}").andExpect(status().isConflict());
        // Keeping its own name (even with another case) is fine.
        call(admin, put("/api/admin/categories/" + id), "{\"name\":\"ZZADMIN NEW\"}").andExpect(status().isOk());
        call(admin, put("/api/admin/categories/999999999"), "{\"name\":\"ZZAdmin Ghost\"}").andExpect(status().isNotFound());
    }

    @Test
    void anEmptyCategoryCanBeDeletedButOneWithMessagesCannot() throws Exception {
        ResultActions empty = category(admin, "ZZAdmin Empty", null);
        String emptyId = read(empty, "$.id");
        String emptyRoom = read(empty, "$.roomId");
        call(admin, delete("/api/admin/categories/" + emptyId)).andExpect(status().isNoContent());
        flush();
        call(user, get("/api/rooms/" + emptyRoom)).andExpect(status().isNotFound());
        call(user, get("/api/categories")).andExpect(jsonPath("$[*].name").value(not(hasItem("ZZAdmin Empty"))));
        call(admin, delete("/api/admin/categories/" + emptyId)).andExpect(status().isNotFound());

        ResultActions busy = category(admin, "ZZAdmin Busy", null);
        String busyId = read(busy, "$.id");
        String busyRoom = read(busy, "$.roomId");
        call(user, post("/api/rooms/" + busyRoom + "/messages"), "{\"content\":\"hello\"}").andExpect(status().isCreated());
        call(admin, delete("/api/admin/categories/" + busyId)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This category's chat has messages and cannot be deleted"));
        call(moderator, delete("/api/admin/categories/" + busyId)).andExpect(status().isForbidden());
        call(user, get("/api/rooms/" + busyRoom)).andExpect(status().isOk());
    }

    /**
     * The test runs in one transaction, so changes made through JPA must be pushed to the
     * database before the native room query reads them (in real use every request commits).
     */
    private void flush() {
        entityManager.flush();
        entityManager.clear();
    }

    private ResultActions category(User actor, String name, String description) throws Exception {
        String body = description == null
                ? "{\"name\":\"" + name + "\"}"
                : "{\"name\":\"" + name + "\",\"description\":\"" + description + "\"}";
        return call(actor, post("/api/admin/categories"), body);
    }
}
