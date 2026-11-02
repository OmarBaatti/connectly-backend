package com.connectly.chat;

import com.connectly.moderation.Mute;
import com.connectly.moderation.MuteRepository;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReactionIntegrationTest extends IntegrationTestBase {

    private static final String THUMBS_UP = "👍";
    private static final String FIRE = "🔥";
    private static final String HEART = "❤️";
    private static final String HEART_WITHOUT_SELECTOR = "❤";
    private static final String NOT_ALLOWED = "😀";

    @Autowired
    ChatRoomRepository roomRepository;
    @Autowired
    MuteRepository muteRepository;

    User author, fan, other;
    ChatRoom room;
    String roomUrl;

    @BeforeEach
    void setUp() throws Exception {
        author = createUser(Role.USER);
        fan = createUser(Role.USER);
        other = createUser(Role.USER);
        room = roomRepository.save(new GlobalChatRoom("Reaction test room"));
        String messageId = read(call(author, post("/api/rooms/" + room.getId() + "/messages"), "{\"content\":\"react to me\"}"), "$.id");
        roomUrl = "/api/rooms/" + room.getId() + "/messages/" + messageId;
    }

    @Test
    void theAllowedReactionsAreListed() throws Exception {
        call(fan, get("/api/reactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[0]").value(THUMBS_UP));
    }

    @Test
    void reactionsAreCountedPerEmojiAndRememberWhoReacted() throws Exception {
        react(fan, roomUrl, THUMBS_UP)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].emoji").value(THUMBS_UP))
                .andExpect(jsonPath("$[0].count").value(1))
                .andExpect(jsonPath("$[0].reactedByMe").value(true));
        // Doing it twice changes nothing.
        react(fan, roomUrl, THUMBS_UP).andExpect(jsonPath("$[0].count").value(1));

        react(other, roomUrl, THUMBS_UP).andExpect(jsonPath("$[0].count").value(2));
        react(other, roomUrl, FIRE).andExpect(jsonPath("$.length()").value(2));

        // The message listing shows the counts, and "reactedByMe" depends on who is looking.
        call(fan, get(roomUrl.substring(0, roomUrl.lastIndexOf('/'))))
                .andExpect(jsonPath("$.content[0].reactions[0].emoji").value(THUMBS_UP))
                .andExpect(jsonPath("$.content[0].reactions[0].count").value(2))
                .andExpect(jsonPath("$.content[0].reactions[0].reactedByMe").value(true))
                .andExpect(jsonPath("$.content[0].reactions[1].emoji").value(FIRE))
                .andExpect(jsonPath("$.content[0].reactions[1].reactedByMe").value(false));
    }

    @Test
    void aReactionCanBeTakenBack() throws Exception {
        react(fan, roomUrl, THUMBS_UP);
        react(other, roomUrl, THUMBS_UP);

        call(fan, delete(roomUrl + "/reactions").param("emoji", THUMBS_UP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].count").value(1))
                .andExpect(jsonPath("$[0].reactedByMe").value(false));
        // Removing one you never made is harmless.
        call(fan, delete(roomUrl + "/reactions").param("emoji", FIRE)).andExpect(status().isOk());
        call(other, delete(roomUrl + "/reactions").param("emoji", THUMBS_UP))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void onlyTheAllowedEmojiAreAcceptedAndTheHeartWorksWithOrWithoutItsSelector() throws Exception {
        react(fan, roomUrl, HEART_WITHOUT_SELECTOR).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].emoji").value(HEART));
        react(fan, roomUrl, HEART).andExpect(jsonPath("$[0].count").value(1));

        react(fan, roomUrl, NOT_ALLOWED).andExpect(status().isBadRequest());
        react(fan, roomUrl, "hello").andExpect(status().isBadRequest());
        react(fan, roomUrl, "").andExpect(status().isBadRequest());
        call(fan, put(roomUrl + "/reactions"), "{}").andExpect(status().isBadRequest());
        call(fan, delete(roomUrl + "/reactions").param("emoji", "nope")).andExpect(status().isBadRequest());
    }

    @Test
    void messagesThatDoNotExistOrAreDeletedCannotBeReactedTo() throws Exception {
        react(fan, "/api/rooms/" + room.getId() + "/messages/999999999", THUMBS_UP).andExpect(status().isNotFound());
        react(fan, "/api/rooms/999999999/messages/1", THUMBS_UP).andExpect(status().isNotFound());

        call(author, delete(roomUrl)).andExpect(status().isNoContent());
        react(fan, roomUrl, THUMBS_UP).andExpect(status().isNotFound());
        mvc.perform(put(roomUrl + "/reactions").contentType("application/json").content("{\"emoji\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void mutedUsersCannotReact() throws Exception {
        User moderator = createUser(Role.MODERATOR);
        muteRepository.saveAndFlush(new Mute(fan, moderator, "calm", Instant.now().plus(Duration.ofHours(1))));

        react(fan, roomUrl, THUMBS_UP).andExpect(status().isForbidden());
        react(other, roomUrl, THUMBS_UP).andExpect(status().isOk());
    }

    @Test
    void privateMessagesCanBeReactedToByBothParticipantsOnly() throws Exception {
        String conversation = read(call(author, post("/api/conversations"), "{\"userId\":" + fan.getId() + "}"), "$.id");
        String message = read(call(author, post("/api/conversations/" + conversation + "/messages"), "{\"content\":\"psst\"}"), "$.id");
        String url = "/api/conversations/" + conversation + "/messages/" + message;

        react(fan, url, THUMBS_UP).andExpect(status().isOk()).andExpect(jsonPath("$[0].count").value(1));
        react(author, url, THUMBS_UP).andExpect(jsonPath("$[0].count").value(2));
        react(other, url, THUMBS_UP).andExpect(status().isNotFound());
        call(other, delete(url + "/reactions").param("emoji", THUMBS_UP)).andExpect(status().isNotFound());

        call(fan, get("/api/conversations/" + conversation + "/messages"))
                .andExpect(jsonPath("$.content[0].reactions[0].count").value(2))
                .andExpect(jsonPath("$.content[0].reactions[0].reactedByMe").value(true));
        call(fan, delete(url + "/reactions").param("emoji", THUMBS_UP)).andExpect(jsonPath("$[0].count").value(1));
    }

    private ResultActions react(User user, String messageUrl, String emoji) throws Exception {
        return call(user, put(messageUrl + "/reactions"), "{\"emoji\":\"" + emoji + "\"}");
    }
}
