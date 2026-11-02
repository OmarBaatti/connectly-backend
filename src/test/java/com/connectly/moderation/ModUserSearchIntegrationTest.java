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
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Users are named it_user_N by the test base; searching "it_user_" finds only the ones made here. */
class ModUserSearchIntegrationTest extends IntegrationTestBase {

    @Autowired
    ChatRoomRepository roomRepository;

    User plain, reported, muted, banned, moderator, admin;

    @BeforeEach
    void setUp() throws Exception {
        plain = createUser(Role.USER);
        reported = createUser(Role.USER);
        muted = createUser(Role.USER);
        banned = createUser(Role.USER);
        moderator = createUser(Role.MODERATOR);
        admin = createUser(Role.ADMIN);

        ChatRoom room = roomRepository.save(new GlobalChatRoom("User search room"));
        for (int i = 0; i < 2; i++) {
            String id = read(call(reported, post("/api/rooms/" + room.getId() + "/messages"), "{\"content\":\"bad " + i + "\"}"), "$.id");
            call(plain, post("/api/rooms/" + room.getId() + "/messages/" + id + "/reports"), "{\"reason\":\"r\"}");
        }
        call(moderator, post("/api/moderation/users/" + muted.getId() + "/mutes"), "{\"durationMinutes\":60}");
        call(admin, post("/api/moderation/users/" + banned.getId() + "/ban"), "{}");
    }

    @Test
    void eachUserShowsTheirSanctionsAndOpenReports() throws Exception {
        search("q=it_user_&size=100")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.content[?(@.id == " + reported.getId() + ")].openReports").value(contains(2)))
                .andExpect(jsonPath("$.content[?(@.id == " + plain.getId() + ")].openReports").value(contains(0)))
                .andExpect(jsonPath("$.content[?(@.id == " + banned.getId() + ")].banned").value(contains(true)))
                .andExpect(jsonPath("$.content[?(@.id == " + plain.getId() + ")].banned").value(contains(false)))
                .andExpect(jsonPath("$.content[?(@.id == " + muted.getId() + ")].mutedUntil").isNotEmpty())
                .andExpect(jsonPath("$.content[?(@.id == " + plain.getId() + ")].mutedUntil").value(contains(nullValue())));
    }

    @Test
    void moderatorsNeverSeeEmailsOrRealNames() throws Exception {
        search("q=it_user_&size=100")
                .andExpect(content().string(not(containsString("@test.dev"))))
                .andExpect(content().string(not(containsString("passwordHash"))))
                .andExpect(content().string(not(containsString("lastName"))));
    }

    @Test
    void filtersCombineAndSortsWork() throws Exception {
        search("q=it_user_&banned=true").andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(banned.getId().intValue()));
        search("q=it_user_&reported=true").andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(reported.getId().intValue()));
        search("q=it_user_&role=MODERATOR").andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(moderator.getId().intValue()));
        search("q=it_user_&role=USER&banned=false&reported=false").andExpect(jsonPath("$.totalElements").value(2));

        search("q=it_user_&sort=REPORTS&size=1").andExpect(jsonPath("$.content[0].id").value(reported.getId().intValue()))
                .andExpect(jsonPath("$.totalPages").value(6));
        search("q=it_user_&sort=REGISTERED&size=1").andExpect(jsonPath("$.content[0].id").value(admin.getId().intValue()));
    }

    @Test
    void searchTextIsLiteralAndParametersAreChecked() throws Exception {
        search("q=%").andExpect(jsonPath("$.totalElements").value(0));
        search("q=" + muted.getUsername().toUpperCase()).andExpect(jsonPath("$.totalElements").value(1));
        search("sort=NOPE").andExpect(status().isBadRequest());
        search("role=KING").andExpect(status().isBadRequest());
        search("banned=maybe").andExpect(status().isBadRequest());
        search("size=101").andExpect(status().isBadRequest());
    }

    private ResultActions search(String query) throws Exception {
        return call(moderator, get("/api/moderation/users?" + query));
    }
}
