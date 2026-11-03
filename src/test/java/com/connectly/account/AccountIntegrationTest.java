package com.connectly.account;

import com.connectly.chat.ChatRoomRepository;
import com.connectly.chat.GlobalChatRoom;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

/** Downloading one's own data and deleting one's account. */
class AccountIntegrationTest extends IntegrationTestBase {

    @Autowired
    ChatRoomRepository rooms;
    @PersistenceContext
    EntityManager em;

    User alice;
    User bob;
    long room;

    @BeforeEach
    void setUp() {
        alice = createUser(Role.USER);
        bob = createUser(Role.USER);
        room = rooms.save(new GlobalChatRoom("Account test")).getId();
    }

    private String deleteBody(String password) {
        return "{\"password\":\"" + password + "\"}";
    }

    private long postRoomMessage(User user, String text) throws Exception {
        return Long.parseLong(read(call(user, post("/api/rooms/" + room + "/messages"), "{\"content\":\"" + text + "\"}").andExpect(status().isCreated()), "$.id"));
    }

    private long openConversation(User from, User with) throws Exception {
        return Long.parseLong(read(call(from, post("/api/conversations"), "{\"userId\":" + with.getId() + "}").andExpect(status().is2xxSuccessful()), "$.id"));
    }

    private void flushAndForget() {
        em.flush();
        em.clear();
    }

    @Test
    void theExportHoldsWhatTheUserWroteAndNothingOfOthers() throws Exception {
        long mine = postRoomMessage(alice, "my room message");
        long theirs = postRoomMessage(bob, "bob's room message");
        long chat = openConversation(alice, bob);
        call(alice, post("/api/conversations/" + chat + "/messages"), "{\"content\":\"hello bob\"}").andExpect(status().isCreated());
        call(bob, post("/api/conversations/" + chat + "/messages"), "{\"content\":\"hello alice\"}").andExpect(status().isCreated());
        call(alice, post("/api/friends/requests"), "{\"userId\":" + bob.getId() + "}").andExpect(status().isCreated());
        call(alice, put("/api/rooms/" + room + "/messages/" + theirs + "/reactions"), "{\"emoji\":\"👍\"}").andExpect(status().isOk());
        flushAndForget();

        call(alice, get("/api/users/me/export"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("connectly-data.json")))
                .andExpect(jsonPath("$.profile.email").value(alice.getEmail()))
                .andExpect(jsonPath("$.profile.username").value(alice.getUsername()))
                .andExpect(jsonPath("$.roomMessages", hasSize(1)))
                .andExpect(jsonPath("$.roomMessages[0].id").value(mine))
                .andExpect(jsonPath("$.roomMessages[0].room").value("Account test"))
                .andExpect(jsonPath("$.roomMessages[0].content").value("my room message"))
                .andExpect(jsonPath("$.directMessages", hasSize(1)))
                .andExpect(jsonPath("$.directMessages[0].with").value(bob.getUsername()))
                .andExpect(jsonPath("$.directMessages[0].content").value("hello bob"))
                .andExpect(jsonPath("$.friends", hasSize(1)))
                .andExpect(jsonPath("$.friends[0].username").value(bob.getUsername()))
                .andExpect(jsonPath("$.friends[0].direction").value("OUTGOING"))
                .andExpect(jsonPath("$.reactionsGiven", hasSize(1)))
                .andExpect(jsonPath("$.reactionsGiven[0].messageId").value(theirs));
    }

    @Test
    void theExportOfSomeoneWithNothingIsStillAValidDocument() throws Exception {
        call(bob, get("/api/users/me/export"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomMessages", hasSize(0)))
                .andExpect(jsonPath("$.directMessages", hasSize(0)))
                .andExpect(jsonPath("$.friends", hasSize(0)))
                .andExpect(jsonPath("$.reactionsGiven", hasSize(0)));
    }

    @Test
    void aLoginIsNeededToExportOrDelete() throws Exception {
        mvc.perform(get("/api/users/me/export")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/users/me").contentType("application/json").content(deleteBody("x"))).andExpect(status().isUnauthorized());
    }

    @Test
    void aWrongPasswordDeletesNothing() throws Exception {
        call(alice, delete("/api/users/me"), deleteBody("not-the-password")).andExpect(status().isBadRequest());
        call(alice, delete("/api/users/me"), "{\"password\":\"\"}").andExpect(status().isBadRequest());

        call(alice, get("/api/users/me")).andExpect(status().isOk());
    }

    @Test
    void deletingRemovesThePersonAndLeavesTheirMessagesAsDeleted() throws Exception {
        long message = postRoomMessage(alice, "something personal");
        long chat = openConversation(alice, bob);
        call(alice, post("/api/conversations/" + chat + "/messages"), "{\"content\":\"private words\"}").andExpect(status().isCreated());
        call(alice, post("/api/friends/requests"), "{\"userId\":" + bob.getId() + "}").andExpect(status().isCreated());
        call(bob, put("/api/rooms/" + room + "/messages/" + message + "/reactions"), "{\"emoji\":\"👍\"}").andExpect(status().isOk());
        flushAndForget();

        call(alice, delete("/api/users/me"), deleteBody(PASSWORD)).andExpect(status().isNoContent());
        flushAndForget();

        User stub = userRepository.findById(alice.getId()).orElseThrow();
        assertThat(stub.getEmail()).isEqualTo("deleted-" + alice.getId() + "@deleted.invalid");
        assertThat(stub.getUsername()).isEqualTo("deleted-" + alice.getId());
        assertThat(stub.getDeletedAt()).isNotNull();
        assertThat(stub.getProfileImageUrl()).isNull();
        assertThat(stub.isListed()).isFalse();
        assertThat(userLocationRepository.findByUserId(alice.getId())).isEmpty();

        // Others see no trace: the message is gone from the room, the conversation is empty, the request vanished.
        call(bob, get("/api/rooms/" + room + "/messages")).andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)));
        call(bob, get("/api/conversations/" + chat + "/messages")).andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)));
        call(bob, get("/api/friends/requests?direction=INCOMING")).andExpect(jsonPath("$.content", hasSize(0)));
        call(bob, get("/api/notifications/summary")).andExpect(jsonPath("$.unreadMessages").value(0));
    }

    @Test
    void theDeletedAccountCannotBeUsedFoundOrLoggedInTo() throws Exception {
        call(alice, delete("/api/users/me"), deleteBody(PASSWORD)).andExpect(status().isNoContent());
        flushAndForget();

        // The access token that was valid a moment ago no longer works, nor does the old email.
        call(alice, get("/api/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType("application/json").content("{\"email\":\"" + alice.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized());
        // Nobody can open the profile or find the person.
        call(bob, get("/api/users/" + alice.getId())).andExpect(status().isNotFound());
        call(bob, get("/api/people?q=deleted-" + alice.getId())).andExpect(jsonPath("$.content", hasSize(0)));
        User moderator = createUser(Role.MODERATOR);
        call(moderator, get("/api/moderation/users?q=deleted-" + alice.getId())).andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void anAdminCannotDeleteTheirOwnAccount() throws Exception {
        User admin = createUser(Role.ADMIN);

        call(admin, delete("/api/users/me"), deleteBody(PASSWORD)).andExpect(status().isConflict());

        call(admin, get("/api/users/me")).andExpect(status().isOk());
    }

    @Test
    void aBannedUserCannotLeaveToEscapeTheBan() throws Exception {
        User admin = createUser(Role.ADMIN);
        call(admin, post("/api/moderation/users/" + alice.getId() + "/ban"), "{\"reason\":\"test\"}").andExpect(status().isCreated());
        flushAndForget();

        // A banned user is refused at the door, so the deletion never even reaches the rule.
        call(alice, delete("/api/users/me"), deleteBody(PASSWORD)).andExpect(status().isUnauthorized());
    }
}
