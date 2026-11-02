package com.connectly.social;

import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FriendIntegrationTest extends IntegrationTestBase {

    User alice, bob, carol;

    @BeforeEach
    void setUp() {
        alice = createUser(Role.USER);
        bob = createUser(Role.USER);
        carol = createUser(Role.USER);
    }

    @Test
    void aRequestIsPendingForBothSidesUntilAccepted() throws Exception {
        String id = read(request(alice, bob).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.direction").value("OUTGOING"))
                .andExpect(jsonPath("$.user.id").value(bob.getId().intValue())), "$.id");

        call(bob, get("/api/friends/requests"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].direction").value("INCOMING"))
                .andExpect(jsonPath("$.content[0].user.username").value(alice.getUsername()));
        call(alice, get("/api/friends/requests").param("direction", "OUTGOING"))
                .andExpect(jsonPath("$.content[0].id").value(Integer.parseInt(id)));
        call(alice, get("/api/friends/requests")).andExpect(jsonPath("$.totalElements").value(0));
        call(alice, get("/api/friends")).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void onlyTheRecipientCanAcceptAndThenBothAreFriends() throws Exception {
        String id = read(request(alice, bob), "$.id");

        call(alice, post("/api/friends/requests/" + id + "/accept")).andExpect(status().isNotFound());
        call(carol, post("/api/friends/requests/" + id + "/accept")).andExpect(status().isNotFound());
        call(bob, post("/api/friends/requests/" + id + "/accept"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        call(bob, post("/api/friends/requests/" + id + "/accept")).andExpect(status().isNotFound());

        call(alice, get("/api/friends")).andExpect(jsonPath("$.content[0].user.id").value(bob.getId().intValue()))
                .andExpect(jsonPath("$.content[0].since").isNotEmpty());
        call(bob, get("/api/friends")).andExpect(jsonPath("$.content[0].user.id").value(alice.getId().intValue()));
        call(bob, get("/api/friends/requests")).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void askingSomeoneWhoAlreadyAskedYouMakesYouFriendsAtOnce() throws Exception {
        request(alice, bob).andExpect(status().isCreated());

        request(bob, alice).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        call(alice, get("/api/friends")).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void invalidRequestsAreRefused() throws Exception {
        request(alice, alice).andExpect(status().isBadRequest());
        call(alice, post("/api/friends/requests"), "{\"userId\":999999999}").andExpect(status().isNotFound());
        call(alice, post("/api/friends/requests"), "{}").andExpect(status().isBadRequest());
        call(alice, post("/api/friends/requests"), "{\"userId\":0}").andExpect(status().isBadRequest());

        request(alice, bob).andExpect(status().isCreated());
        request(alice, bob).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You already sent a request to this user"));
        call(bob, post("/api/friends/requests/" + read(call(alice, get("/api/friends/requests").param("direction", "OUTGOING")), "$.content[0].id") + "/accept"))
                .andExpect(status().isOk());
        request(alice, bob).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("You are already friends"));
        request(bob, alice).andExpect(status().isConflict());

        mvc.perform(get("/api/friends")).andExpect(status().isUnauthorized());
    }

    @Test
    void senderCancelsAndRecipientDeclinesAndStrangersCannot() throws Exception {
        String cancelled = read(request(alice, bob), "$.id");
        call(carol, delete("/api/friends/requests/" + cancelled)).andExpect(status().isNotFound());
        call(alice, delete("/api/friends/requests/" + cancelled)).andExpect(status().isNoContent());
        call(bob, get("/api/friends/requests")).andExpect(jsonPath("$.totalElements").value(0));

        String declined = read(request(alice, bob), "$.id");
        call(bob, delete("/api/friends/requests/" + declined)).andExpect(status().isNoContent());
        call(bob, delete("/api/friends/requests/" + declined)).andExpect(status().isNotFound());

        // After a decline either side can try again.
        request(bob, alice).andExpect(status().isCreated());
    }

    @Test
    void eitherSideCanUnfriendAndOnlyRealFriendsCanBeUnfriended() throws Exception {
        String id = read(request(alice, bob), "$.id");
        call(bob, post("/api/friends/requests/" + id + "/accept")).andExpect(status().isOk());

        call(carol, delete("/api/friends/" + alice.getId())).andExpect(status().isNotFound());
        call(bob, delete("/api/friends/" + alice.getId())).andExpect(status().isNoContent());
        call(alice, get("/api/friends")).andExpect(jsonPath("$.totalElements").value(0));
        call(alice, delete("/api/friends/" + bob.getId())).andExpect(status().isNotFound());
    }

    @Test
    void friendsArePaginatedMostRecentFirst() throws Exception {
        befriend(alice, bob);
        befriend(alice, carol);
        User dave = createUser(Role.USER);
        befriend(alice, dave);

        call(alice, get("/api/friends").param("size", "2"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[*].user.id").value(contains(dave.getId().intValue(), carol.getId().intValue())));
        call(alice, get("/api/friends").param("size", "2").param("page", "1"))
                .andExpect(jsonPath("$.content[*].user.id").value(contains(bob.getId().intValue())));
        call(alice, get("/api/friends").param("size", "0")).andExpect(status().isBadRequest());
        call(alice, get("/api/friends/requests").param("direction", "SIDEWAYS")).andExpect(status().isBadRequest());
    }

    private ResultActions request(User from, User to) throws Exception {
        return call(from, post("/api/friends/requests"), "{\"userId\":" + to.getId() + "}");
    }

    private void befriend(User a, User b) throws Exception {
        String id = read(request(a, b), "$.id");
        call(b, post("/api/friends/requests/" + id + "/accept")).andExpect(status().isOk());
    }
}
