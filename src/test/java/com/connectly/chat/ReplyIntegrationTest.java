package com.connectly.chat;

import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A message can answer another one in the same chat; the answer carries a short quote of what it answers. */
class ReplyIntegrationTest extends IntegrationTestBase {

    @Autowired
    ChatRoomRepository rooms;

    User alice;
    User bob;
    long room;
    long otherRoom;

    @BeforeEach
    void setUp() {
        alice = createUser(Role.USER);
        bob = createUser(Role.USER);
        room = rooms.save(new GlobalChatRoom("Reply test")).getId();
        otherRoom = rooms.save(new GlobalChatRoom("Reply test two")).getId();
    }

    private long say(User user, long inRoom, String text, Long replyTo) throws Exception {
        String body = "{\"content\":\"" + text + "\"" + (replyTo == null ? "" : ",\"replyToId\":" + replyTo) + "}";
        return Long.parseLong(read(call(user, post("/api/rooms/" + inRoom + "/messages"), body).andExpect(status().isCreated()), "$.id"));
    }

    @Test
    void aReplyQuotesTheMessageItAnswers() throws Exception {
        long original = say(alice, room, "Anyone up for chess tonight?", null);

        call(bob, post("/api/rooms/" + room + "/messages"), "{\"content\":\"Yes, count me in\",\"replyToId\":" + original + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replyTo.id").value(original))
                .andExpect(jsonPath("$.replyTo.authorName").value(alice.getUsername()))
                .andExpect(jsonPath("$.replyTo.excerpt").value("Anyone up for chess tonight?"))
                .andExpect(jsonPath("$.replyTo.deleted").value(false));
    }

    @Test
    void anOrdinaryMessageHasNoReply() throws Exception {
        call(alice, post("/api/rooms/" + room + "/messages"), "{\"content\":\"hello\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replyTo").value(nullValue()));
    }

    @Test
    void theQuoteComesBackWhenTheChatIsRead() throws Exception {
        long original = say(alice, room, "first", null);
        say(bob, room, "second", original);

        call(alice, get("/api/rooms/" + room + "/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].replyTo.excerpt").value("first"))
                .andExpect(jsonPath("$.content[1].replyTo").value(nullValue()));
    }

    @Test
    void aLongMessageIsQuotedByItsFirstWordsOnly() throws Exception {
        long original = say(alice, room, "word ".repeat(100).trim(), null);

        call(bob, post("/api/rooms/" + room + "/messages"), "{\"content\":\"ok\",\"replyToId\":" + original + "}")
                .andExpect(jsonPath("$.replyTo.excerpt").value(endsWith("…")));
    }

    @Test
    void youCannotAnswerAMessageFromAnotherChatOrOneThatDoesNotExist() throws Exception {
        long elsewhere = say(alice, otherRoom, "in another room", null);

        call(bob, post("/api/rooms/" + room + "/messages"), "{\"content\":\"x\",\"replyToId\":" + elsewhere + "}").andExpect(status().isBadRequest());
        call(bob, post("/api/rooms/" + room + "/messages"), "{\"content\":\"x\",\"replyToId\":999999999}").andExpect(status().isBadRequest());
        call(bob, post("/api/rooms/" + room + "/messages"), "{\"content\":\"x\",\"replyToId\":0}").andExpect(status().isBadRequest());
    }

    @Test
    void youCannotAnswerADeletedMessage() throws Exception {
        long original = say(alice, room, "oops", null);
        call(alice, delete("/api/rooms/" + room + "/messages/" + original)).andExpect(status().isNoContent());

        call(bob, post("/api/rooms/" + room + "/messages"), "{\"content\":\"x\",\"replyToId\":" + original + "}").andExpect(status().isBadRequest());
    }

    @Test
    void deletingTheOriginalLaterRemovesWhatWasSaidFromTheQuote() throws Exception {
        long original = say(alice, room, "something I regret", null);
        say(bob, room, "agreed", original);
        call(alice, delete("/api/rooms/" + room + "/messages/" + original)).andExpect(status().isNoContent());

        call(bob, get("/api/rooms/" + room + "/messages"))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].replyTo.deleted").value(true))
                .andExpect(jsonPath("$.content[0].replyTo.excerpt").value(nullValue()))
                .andExpect(jsonPath("$.content[0].replyTo.authorName").value(nullValue()));
    }

    @Test
    void editingKeepsTheReplyAndIgnoresAReplyIdInTheBody() throws Exception {
        long original = say(alice, room, "base", null);
        long answer = say(bob, room, "answer", original);

        call(bob, patch("/api/rooms/" + room + "/messages/" + answer), "{\"content\":\"answer, edited\",\"replyToId\":" + answer + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replyTo.id").value(original));
    }

    @Test
    void privateMessagesCanBeAnsweredToo() throws Exception {
        long chat = Long.parseLong(read(call(alice, post("/api/conversations"), "{\"userId\":" + bob.getId() + "}").andExpect(status().is2xxSuccessful()), "$.id"));
        long first = Long.parseLong(read(call(alice, post("/api/conversations/" + chat + "/messages"), "{\"content\":\"coffee?\"}").andExpect(status().isCreated()), "$.id"));

        call(bob, post("/api/conversations/" + chat + "/messages"), "{\"content\":\"sure\",\"replyToId\":" + first + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replyTo.excerpt").value("coffee?"))
                .andExpect(jsonPath("$.replyTo.authorName").value(alice.getUsername()));

        // a message of another conversation, or of a room, cannot be answered here
        User carol = createUser(Role.USER);
        long other = Long.parseLong(read(call(alice, post("/api/conversations"), "{\"userId\":" + carol.getId() + "}").andExpect(status().is2xxSuccessful()), "$.id"));
        long foreign = Long.parseLong(read(call(alice, post("/api/conversations/" + other + "/messages"), "{\"content\":\"hi carol\"}").andExpect(status().isCreated()), "$.id"));
        call(bob, post("/api/conversations/" + chat + "/messages"), "{\"content\":\"x\",\"replyToId\":" + foreign + "}").andExpect(status().isBadRequest());
        long roomMessage = say(alice, room, "public", null);
        call(bob, post("/api/conversations/" + chat + "/messages"), "{\"content\":\"x\",\"replyToId\":" + roomMessage + "}").andExpect(status().isBadRequest());
    }
}
