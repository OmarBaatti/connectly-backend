package com.connectly.notification;

import com.connectly.moderation.Mute;
import com.connectly.moderation.MuteRepository;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The numbers behind the bell: unread private messages, friend requests, an active mute. */
class NotificationIntegrationTest extends IntegrationTestBase {

    @Autowired
    MuteRepository mutes;
    @PersistenceContext
    EntityManager em;

    User alice;
    User bob;
    User carol;

    @BeforeEach
    void setUp() {
        alice = createUser(Role.USER);
        bob = createUser(Role.USER);
        carol = createUser(Role.USER);
    }

    private long open(User from, User with) throws Exception {
        return Long.parseLong(read(call(from, post("/api/conversations"), "{\"userId\":" + with.getId() + "}").andExpect(status().is2xxSuccessful()), "$.id"));
    }

    private long send(User from, long conversation, String text) throws Exception {
        return Long.parseLong(read(call(from, post("/api/conversations/" + conversation + "/messages"), "{\"content\":\"" + text + "\"}").andExpect(status().isCreated()), "$.id"));
    }

    private ResultActions summary(User user) throws Exception {
        // The counts are native SQL; changes made through Hibernate in this test's transaction must reach the database first.
        em.flush();
        return call(user, get("/api/notifications/summary")).andExpect(status().isOk());
    }

    @Test
    void nothingIsWaitingForANewUser() throws Exception {
        summary(alice)
                .andExpect(jsonPath("$.unreadMessages").value(0))
                .andExpect(jsonPath("$.unreadConversations").value(0))
                .andExpect(jsonPath("$.incomingFriendRequests").value(0))
                .andExpect(jsonPath("$.mutedUntil").value(nullValue()));
    }

    @Test
    void messagesFromOthersAreUnreadButYourOwnAreNot() throws Exception {
        long chat = open(alice, bob);
        send(alice, chat, "hello bob");
        send(alice, chat, "are you there?");

        summary(alice).andExpect(jsonPath("$.unreadMessages").value(0));
        summary(bob)
                .andExpect(jsonPath("$.unreadMessages").value(2))
                .andExpect(jsonPath("$.unreadConversations").value(1));
    }

    @Test
    void theInboxShowsHowManyAreUnreadInEachConversation() throws Exception {
        long withBob = open(alice, bob);
        long withCarol = open(alice, carol);
        send(bob, withBob, "one");
        send(bob, withBob, "two");
        send(carol, withCarol, "three");

        em.flush();
        call(alice, get("/api/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id==" + withBob + ")].unreadCount").value(org.hamcrest.Matchers.contains(2)))
                .andExpect(jsonPath("$.content[?(@.id==" + withCarol + ")].unreadCount").value(org.hamcrest.Matchers.contains(1)));
        summary(alice).andExpect(jsonPath("$.unreadMessages").value(3)).andExpect(jsonPath("$.unreadConversations").value(2));
    }

    @Test
    void openingAConversationClearsItsUnreadCountAndLaterMessagesCountAgain() throws Exception {
        long chat = open(alice, bob);
        send(bob, chat, "first");
        send(bob, chat, "second");

        call(alice, post("/api/conversations/" + chat + "/read")).andExpect(status().isNoContent());
        summary(alice).andExpect(jsonPath("$.unreadMessages").value(0));

        send(bob, chat, "third");
        summary(alice).andExpect(jsonPath("$.unreadMessages").value(1));
        em.flush();
        call(alice, get("/api/conversations")).andExpect(jsonPath("$.content[0].unreadCount").value(1));
    }

    @Test
    void readingIsPerPersonAndPerConversation() throws Exception {
        long withBob = open(alice, bob);
        long withCarol = open(alice, carol);
        send(alice, withBob, "to bob");
        send(bob, withBob, "to alice");
        send(carol, withCarol, "to alice");

        call(alice, post("/api/conversations/" + withBob + "/read")).andExpect(status().isNoContent());

        summary(alice).andExpect(jsonPath("$.unreadMessages").value(1));
        summary(bob).andExpect(jsonPath("$.unreadMessages").value(1));   // alice's read does not mark bob's
    }

    @Test
    void deletedMessagesAreNotUnread() throws Exception {
        long chat = open(alice, bob);
        long message = send(bob, chat, "oops");
        send(bob, chat, "keep");

        call(bob, delete("/api/conversations/" + chat + "/messages/" + message)).andExpect(status().isNoContent());

        summary(alice).andExpect(jsonPath("$.unreadMessages").value(1));
    }

    @Test
    void onlyParticipantsCanMarkAConversationRead() throws Exception {
        long chat = open(alice, bob);

        call(carol, post("/api/conversations/" + chat + "/read")).andExpect(status().isNotFound());
        call(alice, post("/api/conversations/999999999/read")).andExpect(status().isNotFound());
    }

    @Test
    void friendRequestsWaitForTheAddresseeUntilTheyAreAnswered() throws Exception {
        long request = Long.parseLong(read(call(alice, post("/api/friends/requests"), "{\"userId\":" + bob.getId() + "}").andExpect(status().isCreated()), "$.id"));

        summary(bob).andExpect(jsonPath("$.incomingFriendRequests").value(1));
        summary(alice).andExpect(jsonPath("$.incomingFriendRequests").value(0));   // the sender is not notified of their own request

        call(bob, post("/api/friends/requests/" + request + "/accept")).andExpect(status().isOk());
        summary(bob).andExpect(jsonPath("$.incomingFriendRequests").value(0));
    }

    @Test
    void anActiveMuteIsReportedWithItsEndAndAnExpiredOneIsNot() throws Exception {
        Instant until = Instant.now().plus(Duration.ofMinutes(30));
        mutes.saveAndFlush(new Mute(alice, createUser(Role.MODERATOR), "test", until));
        mutes.saveAndFlush(new Mute(bob, createUser(Role.MODERATOR), "old", Instant.now().minus(Duration.ofMinutes(5))));

        summary(alice).andExpect(jsonPath("$.mutedUntil").isNotEmpty());
        summary(bob).andExpect(jsonPath("$.mutedUntil").value(nullValue()));
    }

    @Test
    void aLoginIsNeeded() throws Exception {
        mvc.perform(get("/api/notifications/summary")).andExpect(status().isUnauthorized());
    }
}
