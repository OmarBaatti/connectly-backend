package com.connectly.moderation;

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
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SanctionIntegrationTest extends IntegrationTestBase {

    @Autowired
    ChatRoomRepository roomRepository;

    User user, other, moderator, otherModerator, admin, otherAdmin;
    ChatRoom room;

    @BeforeEach
    void setUp() {
        user = createUser(Role.USER);
        other = createUser(Role.USER);
        moderator = createUser(Role.MODERATOR);
        otherModerator = createUser(Role.MODERATOR);
        admin = createUser(Role.ADMIN);
        otherAdmin = createUser(Role.ADMIN);
        room = roomRepository.save(new GlobalChatRoom("Sanction test room"));
    }

    @Test
    void moderationEndpointsAreForStaffOnly() throws Exception {
        call(user, get("/api/moderation/users")).andExpect(status().isForbidden());
        call(user, post("/api/moderation/users/" + other.getId() + "/mutes"), "{\"durationMinutes\":5}")
                .andExpect(status().isForbidden());
        call(user, get("/api/moderation/reports")).andExpect(status().isForbidden());
        mvc.perform(get("/api/moderation/users")).andExpect(status().isUnauthorized());

        call(moderator, get("/api/moderation/users")).andExpect(status().isOk());
        call(admin, get("/api/moderation/users")).andExpect(status().isOk());
    }

    @Test
    void aMutedUserCannotWriteAnywhereUntilTheMuteIsLifted() throws Exception {
        mute(moderator, user, 30, "spamming").andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.user.id").value(user.getId().intValue()))
                .andExpect(jsonPath("$.mutedBy.id").value(moderator.getId().intValue()))
                .andExpect(jsonPath("$.reason").value("spamming"));

        postInRoom(user).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("You are muted until")));
        call(user, post("/api/conversations"), "{\"userId\":" + other.getId() + "}").andExpect(status().isCreated());
        postInRoom(other).andExpect(status().isCreated());

        call(moderator, get("/api/moderation/mutes"))
                .andExpect(jsonPath("$.content[*].user.id").value(hasItem(user.getId().intValue())));

        call(moderator, delete("/api/moderation/users/" + user.getId() + "/mutes")).andExpect(status().isNoContent());
        postInRoom(user).andExpect(status().isCreated());
        call(moderator, delete("/api/moderation/users/" + user.getId() + "/mutes")).andExpect(status().isNotFound());
        call(moderator, get("/api/moderation/mutes"))
                .andExpect(jsonPath("$.content[*].user.id").value(org.hamcrest.Matchers.not(hasItem(user.getId().intValue()))));
        call(moderator, get("/api/moderation/mutes").param("activeOnly", "false"))
                .andExpect(jsonPath("$.content[*].user.id").value(hasItem(user.getId().intValue())));
    }

    @Test
    void muteDurationIsBoundedAndTargetsMustExist() throws Exception {
        for (String body : new String[]{"{}", "{\"durationMinutes\":0}", "{\"durationMinutes\":43201}", "{\"durationMinutes\":-5}"}) {
            call(moderator, post("/api/moderation/users/" + user.getId() + "/mutes"), body).andExpect(status().isBadRequest());
        }
        mute(moderator, user, 43200, null).andExpect(status().isCreated());
        call(moderator, post("/api/moderation/users/999999999/mutes"), "{\"durationMinutes\":5}").andExpect(status().isNotFound());
    }

    @Test
    void youCanOnlySanctionSomeoneBelowYourRankAndNeverYourself() throws Exception {
        mute(moderator, moderator, 5, null).andExpect(status().isBadRequest());
        mute(moderator, otherModerator, 5, null).andExpect(status().isForbidden());
        mute(moderator, admin, 5, null).andExpect(status().isForbidden());
        ban(moderator, otherModerator).andExpect(status().isForbidden());
        ban(moderator, admin).andExpect(status().isForbidden());

        mute(admin, moderator, 5, null).andExpect(status().isCreated());
        ban(admin, otherModerator).andExpect(status().isCreated());
        mute(admin, otherAdmin, 5, null).andExpect(status().isForbidden());
        ban(admin, otherAdmin).andExpect(status().isForbidden());
        ban(admin, admin).andExpect(status().isBadRequest());

        mute(moderator, user, 5, null).andExpect(status().isCreated());
        ban(moderator, other).andExpect(status().isCreated());
    }

    @Test
    void aBannedUserIsLockedOutUntilUnbanned() throws Exception {
        call(user, get("/api/auth/me")).andExpect(status().isOk());

        call(moderator, post("/api/moderation/users/" + user.getId() + "/ban"), "{\"reason\":\"harassment\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.reason").value("harassment"));
        // The token they already hold stops working, and logging in is refused.
        call(user, get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("This account is banned"));

        ban(moderator, user).andExpect(status().isConflict());
        call(moderator, get("/api/moderation/bans"))
                .andExpect(jsonPath("$.content[*].user.id").value(hasItem(user.getId().intValue())));

        call(moderator, delete("/api/moderation/users/" + user.getId() + "/ban")).andExpect(status().isNoContent());
        call(user, get("/api/auth/me")).andExpect(status().isOk());
        call(moderator, delete("/api/moderation/users/" + user.getId() + "/ban")).andExpect(status().isNotFound());
        call(moderator, get("/api/moderation/bans"))
                .andExpect(jsonPath("$.content[*].user.id").value(org.hamcrest.Matchers.not(hasItem(user.getId().intValue()))));
        call(moderator, get("/api/moderation/bans").param("activeOnly", "false"))
                .andExpect(jsonPath("$.content[0].liftedAt").isNotEmpty());
    }

    @Test
    void aBanNeedsNoBodyAndTheHistoryKeepsRepeatedBans() throws Exception {
        call(moderator, post("/api/moderation/users/" + user.getId() + "/ban")).andExpect(status().isCreated());
        call(moderator, delete("/api/moderation/users/" + user.getId() + "/ban")).andExpect(status().isNoContent());
        call(moderator, post("/api/moderation/users/" + user.getId() + "/ban"), "{\"reason\":\"again\"}")
                .andExpect(status().isCreated());

        call(moderator, get("/api/moderation/bans").param("activeOnly", "false"))
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
        call(moderator, post("/api/moderation/users/" + user.getId() + "/ban"), "{\"reason\":\"" + "x".repeat(501) + "\"}")
                .andExpect(status().isBadRequest());
    }

    // --- helpers -------------------------------------------------------------------------

    private ResultActions mute(User actor, User target, int minutes, String reason) throws Exception {
        String body = reason == null
                ? "{\"durationMinutes\":" + minutes + "}"
                : "{\"durationMinutes\":" + minutes + ",\"reason\":\"" + reason + "\"}";
        return call(actor, post("/api/moderation/users/" + target.getId() + "/mutes"), body);
    }

    private ResultActions ban(User actor, User target) throws Exception {
        return call(actor, post("/api/moderation/users/" + target.getId() + "/ban"), "{\"reason\":\"test\"}");
    }

    private ResultActions postInRoom(User author) throws Exception {
        return call(author, post("/api/rooms/" + room.getId() + "/messages"), "{\"content\":\"hello\"}");
    }
}
