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

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DirectMessageIntegrationTest extends IntegrationTestBase {

    @Autowired
    MuteRepository muteRepository;
    @Autowired
    jakarta.persistence.EntityManager entityManager;

    User alice, bob, carol, moderator;

    @BeforeEach
    void setUp() {
        alice = createUser(Role.USER);
        bob = createUser(Role.USER);
        carol = createUser(Role.USER);
        moderator = createUser(Role.MODERATOR);
    }

    @Test
    void anyoneCanStartAConversationAndTheSamePairAlwaysGetsTheSameOne() throws Exception {
        String id = read(open(alice, bob).andExpect(status().isCreated())
                .andExpect(jsonPath("$.with.id").value(bob.getId().intValue()))
                .andExpect(jsonPath("$.lastMessage").value(nullValue())), "$.id");

        open(alice, bob).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(Integer.parseInt(id)));
        // From the other side it is the same conversation, but "with" is the other person.
        open(bob, alice).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(Integer.parseInt(id)))
                .andExpect(jsonPath("$.with.id").value(alice.getId().intValue()));
    }

    @Test
    void conversationsNeedAnotherExistingUser() throws Exception {
        open(alice, alice).andExpect(status().isBadRequest());
        call(alice, post("/api/conversations"), "{\"userId\":999999999}").andExpect(status().isNotFound());
        call(alice, post("/api/conversations"), "{}").andExpect(status().isBadRequest());
        mvc.perform(post("/api/conversations").contentType("application/json").content("{\"userId\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void onlyTheTwoParticipantsCanReadOrWrite() throws Exception {
        String id = read(open(alice, bob), "$.id");
        send(alice, id, "secret plan").andExpect(status().isCreated());

        for (User outsider : new User[]{carol, moderator}) {
            call(outsider, get("/api/conversations/" + id + "/messages")).andExpect(status().isNotFound());
            send(outsider, id, "hi").andExpect(status().isNotFound());
        }
        call(bob, get("/api/conversations/" + id + "/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].content").value("secret plan"))
                .andExpect(jsonPath("$.content[0].sender.username").value(alice.getUsername()));
        call(carol, get("/api/conversations")).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void messagesComeNewestFirstInCursorPages() throws Exception {
        String id = read(open(alice, bob), "$.id");
        String[] ids = new String[4];
        for (int i = 0; i < 4; i++) {
            ids[i] = read(send(i % 2 == 0 ? alice : bob, id, "m" + i).andExpect(status().isCreated()), "$.id");
        }

        call(alice, get("/api/conversations/" + id + "/messages").param("size", "3"))
                .andExpect(jsonPath("$.content[*].content").value(contains("m3", "m2", "m1")))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.nextBefore").value(Integer.parseInt(ids[1])));
        call(alice, get("/api/conversations/" + id + "/messages").param("size", "3").param("before", ids[1]))
                .andExpect(jsonPath("$.content[*].content").value(contains("m0")))
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void theInboxListsConversationsMostRecentlyActiveFirstWithTheLastMessage() throws Exception {
        String withBob = read(open(alice, bob), "$.id");
        String withCarol = read(open(alice, carol), "$.id");
        String empty = read(open(alice, moderator), "$.id");

        send(alice, withBob, "hello bob").andExpect(status().isCreated());
        send(carol, withCarol, "hi alice").andExpect(status().isCreated());

        call(alice, get("/api/conversations"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].id").value(contains(
                        Integer.parseInt(withCarol), Integer.parseInt(withBob), Integer.parseInt(empty))))
                .andExpect(jsonPath("$.content[0].lastMessage.content").value("hi alice"))
                .andExpect(jsonPath("$.content[0].lastMessage.fromMe").value(false))
                .andExpect(jsonPath("$.content[1].lastMessage.fromMe").value(true))
                .andExpect(jsonPath("$.content[2].lastMessage").value(nullValue()));

        // A new message moves its conversation to the top.
        send(bob, withBob, "reply").andExpect(status().isCreated());
        call(alice, get("/api/conversations").param("size", "1"))
                .andExpect(jsonPath("$.content[0].id").value(Integer.parseInt(withBob)))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void aDeletedLastMessageDisappearsFromThePreview() throws Exception {
        String id = read(open(alice, bob), "$.id");
        send(alice, id, "first").andExpect(status().isCreated());
        String second = read(send(alice, id, "second"), "$.id");

        call(alice, delete("/api/conversations/" + id + "/messages/" + second)).andExpect(status().isNoContent());
        // The test runs in one transaction, so push the soft delete to the database before the
        // native inbox query reads it (in real use every request commits on its own).
        entityManager.flush();

        call(alice, get("/api/conversations"))
                .andExpect(jsonPath("$.content[0].lastMessage.content").value("first"));
    }

    @Test
    void onlyTheAuthorEditsAndDeletesTheirPrivateMessages() throws Exception {
        String id = read(open(alice, bob), "$.id");
        String message = read(send(alice, id, "original"), "$.id");
        String url = "/api/conversations/" + id + "/messages/" + message;

        call(bob, patch(url), "{\"content\":\"hijack\"}").andExpect(status().isForbidden());
        call(bob, delete(url)).andExpect(status().isForbidden());
        call(carol, patch(url), "{\"content\":\"x\"}").andExpect(status().isNotFound());
        call(moderator, delete(url)).andExpect(status().isNotFound());

        call(alice, patch(url), "{\"content\":\" fixed \"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("fixed"))
                .andExpect(jsonPath("$.editedAt").isNotEmpty());
        call(alice, delete(url)).andExpect(status().isNoContent());
        call(alice, delete(url)).andExpect(status().isNotFound());
        call(bob, get("/api/conversations/" + id + "/messages")).andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void messagesAreValidatedAndMutedUsersCannotWrite() throws Exception {
        String id = read(open(alice, bob), "$.id");

        send(alice, id, "   ").andExpect(status().isBadRequest());
        send(alice, id, "a".repeat(2001)).andExpect(status().isBadRequest());
        call(alice, post("/api/conversations/999999999/messages"), "{\"content\":\"x\"}").andExpect(status().isNotFound());

        muteRepository.saveAndFlush(new Mute(alice, moderator, "spam", Instant.now().plus(Duration.ofHours(1))));
        send(alice, id, "muted").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("You are muted until")));
        // Reading stays possible and the other side can still write.
        call(alice, get("/api/conversations/" + id + "/messages")).andExpect(status().isOk());
        send(bob, id, "still fine").andExpect(status().isCreated());
    }

    private ResultActions open(User from, User to) throws Exception {
        return call(from, post("/api/conversations"), "{\"userId\":" + to.getId() + "}");
    }

    private ResultActions send(User from, String conversationId, String text) throws Exception {
        return call(from, post("/api/conversations/" + conversationId + "/messages"), "{\"content\":\"" + text + "\"}");
    }
}
