package com.connectly.chat;

import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StrangerMessagesIntegrationTest extends IntegrationTestBase {

    User alice, bob, carol;

    @BeforeEach
    void setUp() {
        alice = createUser(Role.USER);
        bob = createUser(Role.USER);
        carol = createUser(Role.USER);
    }

    @Test
    void strangersAreAllowedByDefault() throws Exception {
        call(bob, get("/api/users/me/privacy")).andExpect(jsonPath("$.allowStrangerMessages").value(true));
        call(alice, get("/api/users/" + bob.getId())).andExpect(jsonPath("$.canMessage").value(true));
        open(alice, bob).andExpect(status().isCreated());
    }

    @Test
    void theSettingCanBeChangedAlone() throws Exception {
        call(bob, put("/api/users/me/privacy"), "{\"allowStrangerMessages\": false}")
                .andExpect(jsonPath("$.allowStrangerMessages").value(false))
                .andExpect(jsonPath("$.listed").value(true))
                .andExpect(jsonPath("$.showOnline").value(true));
        call(bob, put("/api/users/me/privacy"), "{\"listed\": false}")
                .andExpect(jsonPath("$.allowStrangerMessages").value(false));
    }

    @Test
    void aStrangerCannotStartAChatWithSomeoneWhoTurnedItOff() throws Exception {
        turnOff(bob);

        open(alice, bob).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("friend request")));
        call(alice, get("/api/users/" + bob.getId())).andExpect(jsonPath("$.canMessage").value(false));
        // The setting guards the one who turned it off, not the other way round.
        open(bob, alice).andExpect(status().isCreated());
    }

    @Test
    void friendsCanAlwaysMessageEachOther() throws Exception {
        turnOff(bob);
        befriend(alice, bob);

        call(alice, get("/api/users/" + bob.getId())).andExpect(jsonPath("$.canMessage").value(true));
        open(alice, bob).andExpect(status().isCreated());
    }

    @Test
    void aPendingRequestIsNotEnough() throws Exception {
        turnOff(bob);
        call(alice, post("/api/friends/requests"), "{\"userId\":" + bob.getId() + "}").andExpect(status().isCreated());

        open(alice, bob).andExpect(status().isForbidden());
    }

    @Test
    void aReplyToSomeoneYouWroteToIsAlwaysPossible() throws Exception {
        String id = read(open(bob, alice).andExpect(status().isCreated()), "$.id");
        send(bob, id, "hello").andExpect(status().isCreated());
        turnOff(bob);

        send(alice, id, "hi back").andExpect(status().isCreated());
        // Someone else is still a stranger.
        open(carol, bob).andExpect(status().isForbidden());
    }

    @Test
    void turningItOffStopsStrangersInAChatYouNeverWroteIn() throws Exception {
        String id = read(open(alice, bob).andExpect(status().isCreated()), "$.id");
        send(alice, id, "first").andExpect(status().isCreated());
        turnOff(bob);

        // Bob never wrote in it, so alice is a stranger now.
        send(alice, id, "again").andExpect(status().isForbidden());
        // Bob can still read and answer, and after that alice can write again.
        call(bob, get("/api/conversations/" + id + "/messages")).andExpect(status().isOk());
        send(bob, id, "ok").andExpect(status().isCreated());
        send(alice, id, "thanks").andExpect(status().isCreated());
    }

    @Test
    void anExistingChatCanStillBeOpened() throws Exception {
        String id = read(open(alice, bob).andExpect(status().isCreated()), "$.id");
        turnOff(bob);

        open(alice, bob).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(Integer.parseInt(id)));
    }

    private void turnOff(User user) throws Exception {
        call(user, put("/api/users/me/privacy"), "{\"allowStrangerMessages\": false}").andExpect(status().isOk());
    }

    private void befriend(User a, User b) throws Exception {
        String id = read(call(a, post("/api/friends/requests"), "{\"userId\":" + b.getId() + "}"), "$.id");
        call(b, post("/api/friends/requests/" + id + "/accept")).andExpect(status().isOk());
    }

    private ResultActions open(User from, User to) throws Exception {
        return call(from, post("/api/conversations"), "{\"userId\":" + to.getId() + "}");
    }

    private ResultActions send(User from, String conversationId, String text) throws Exception {
        return call(from, post("/api/conversations/" + conversationId + "/messages"), "{\"content\":\"" + text + "\"}");
    }
}
