package com.connectly.chat;

import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import com.connectly.geo.Region;
import com.connectly.geo.RegionRepository;
import com.connectly.moderation.Mute;
import com.connectly.moderation.MuteRepository;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.LocationMode;
import com.connectly.user.Role;
import com.connectly.user.User;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.Duration;
import java.time.Instant;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MessageIntegrationTest extends IntegrationTestBase {

    @Autowired
    CountryRepository countryRepository;
    @Autowired
    RegionRepository regionRepository;
    @Autowired
    ChatRoomRepository roomRepository;
    @Autowired
    MuteRepository muteRepository;

    Country testland;
    Region regionOne;
    ChatRoom global, countryRoom, regionRoom, otherRegionRoom;
    User local, countryman, foreigner, anonymous;

    @BeforeEach
    void setUp() {
        testland = countryRepository.save(new Country("ZZ", "Testland", "Testlander", null, 0.0, 0.0));
        Country yonder = countryRepository.save(new Country("YY", "Yonder", "Yonderian", null, 0.0, 0.0));
        regionOne = regionRepository.save(new Region("Region One", testland));
        Region two = regionRepository.save(new Region("Region Two", testland));

        global = roomRepository.save(new GlobalChatRoom("Global test"));
        countryRoom = roomRepository.save(new CountryChatRoom(testland));
        regionRoom = roomRepository.save(new RegionChatRoom(regionOne));
        otherRegionRoom = roomRepository.save(new RegionChatRoom(two));

        local = createUser(Role.USER);
        locate(local, LocationMode.SHIFTED, testland, regionOne);
        countryman = createUser(Role.USER);
        locate(countryman, LocationMode.REGION_ONLY, testland, two);
        foreigner = createUser(Role.USER);
        locate(foreigner, LocationMode.SHIFTED, yonder, null);
        anonymous = createUser(Role.USER);
        locate(anonymous, LocationMode.ANONYMOUS, testland, regionOne);
    }

    @Test
    void theBadgeDependsOnWhoWritesAndWhereAndIsReturnedWithTheMessage() throws Exception {
        post(local, regionRoom, "hi").andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.badge.type").value("LOCAL"))
                .andExpect(jsonPath("$.author.badge.label").value("Local"));
        post(countryman, regionRoom, "hi").andExpect(jsonPath("$.author.badge.type").value("DEMONYM"))
                .andExpect(jsonPath("$.author.badge.label").value("Testlander"));
        post(foreigner, regionRoom, "hi").andExpect(jsonPath("$.author.badge.label").value("Foreigner"));
        post(anonymous, regionRoom, "hi").andExpect(jsonPath("$.author.badge.label").value("Foreigner"));

        post(local, countryRoom, "hi").andExpect(jsonPath("$.author.badge.label").value("Connational"));
        post(countryman, countryRoom, "hi").andExpect(jsonPath("$.author.badge.label").value("Connational"));
        post(foreigner, countryRoom, "hi").andExpect(jsonPath("$.author.badge.label").value("Foreigner"));

        post(local, global, "hi").andExpect(jsonPath("$.author.badge.label").value("Testlander"));
        post(foreigner, global, "hi").andExpect(jsonPath("$.author.badge.label").value("Yonderian"));
        post(anonymous, global, "hi").andExpect(jsonPath("$.author.badge.type").value("ANONYMOUS"));
    }

    @Test
    void goingAnonymousHidesYouInYourOldMessagesToo() throws Exception {
        post(local, countryRoom, "before").andExpect(status().isCreated());
        list(countryRoom, "").andExpect(jsonPath("$.content[0].author.badge.label").value("Connational"));

        locate(local, LocationMode.ANONYMOUS, testland, regionOne);

        list(countryRoom, "").andExpect(jsonPath("$.content[0].author.badge.label").value("Foreigner"));
    }

    @Test
    void messagesAreValidated() throws Exception {
        post(local, regionRoom, "   ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("content"));
        post(local, regionRoom, "a".repeat(2001)).andExpect(status().isBadRequest());
        post(local, regionRoom, "a".repeat(2000)).andExpect(status().isCreated());
        mvc.perform(MockMvcRequestBuilders.post("/api/rooms/" + regionRoom.getId() + "/messages").header(HttpHeaders.AUTHORIZATION, bearer(local))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(MockMvcRequestBuilders.post("/api/rooms/999999999/messages").header(HttpHeaders.AUTHORIZATION, bearer(local))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"x\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(MockMvcRequestBuilders.post("/api/rooms/" + regionRoom.getId() + "/messages")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void contentIsTrimmedAndStoredAsPlainText() throws Exception {
        post(local, regionRoom, "  <b>bold</b>  ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("<b>bold</b>"));
    }

    @Test
    void mutedUsersCannotWriteOrEditUntilTheMuteExpires() throws Exception {
        User moderator = createUser(Role.MODERATOR);
        String id = idOf(post(local, regionRoom, "before mute"));
        muteRepository.saveAndFlush(new Mute(local, moderator, "calm down", Instant.now().plus(Duration.ofHours(1))));

        post(local, regionRoom, "while muted").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("You are muted until")));
        edit(local, regionRoom, id, "edited while muted").andExpect(status().isForbidden());
        // Others are not affected, and a muted user can still read.
        post(foreigner, regionRoom, "fine").andExpect(status().isCreated());
        list(regionRoom, "").andExpect(status().isOk());

        muteRepository.deleteAll();
        muteRepository.saveAndFlush(new Mute(local, moderator, "old", Instant.now().minus(Duration.ofMinutes(1))));
        post(local, regionRoom, "after mute").andExpect(status().isCreated());
    }

    @Test
    void messagesComeNewestFirstInCursorPagesThatStayStableWhileNewOnesArrive() throws Exception {
        String[] ids = new String[5];
        for (int i = 0; i < 5; i++) {
            ids[i] = idOf(post(local, regionRoom, "m" + i));
        }

        ResultActions first = list(regionRoom, "size=2");
        first.andExpect(jsonPath("$.content[*].content").value(contains("m4", "m3")))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.nextBefore").value(Integer.parseInt(ids[3])));

        post(local, regionRoom, "arrived meanwhile").andExpect(status().isCreated());

        list(regionRoom, "size=2&before=" + ids[3])
                .andExpect(jsonPath("$.content[*].content").value(contains("m2", "m1")))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.nextBefore").value(Integer.parseInt(ids[1])));
        list(regionRoom, "size=2&before=" + ids[1])
                .andExpect(jsonPath("$.content[*].content").value(contains("m0")))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.nextBefore").value(nullValue()));
        // Rooms are separate feeds.
        list(otherRegionRoom, "").andExpect(jsonPath("$.content.length()").value(0));
        list(regionRoom, "size=0").andExpect(status().isBadRequest());
        list(regionRoom, "before=0").andExpect(status().isBadRequest());
    }

    @Test
    void authorsCanEditOnlyTheirOwnMessages() throws Exception {
        String id = idOf(post(local, regionRoom, "original"));

        edit(local, regionRoom, id, "  fixed  ").andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("fixed"))
                .andExpect(jsonPath("$.editedAt").isNotEmpty());
        edit(foreigner, regionRoom, id, "hijacked").andExpect(status().isForbidden());
        edit(local, regionRoom, id, " ").andExpect(status().isBadRequest());
        // The message is not reachable through another room's path.
        edit(local, otherRegionRoom, id, "wrong room").andExpect(status().isNotFound());
        list(regionRoom, "").andExpect(jsonPath("$.content[0].content").value("fixed"));
    }

    @Test
    void authorsDeleteTheirOwnMessagesAndModeratorsDeleteAnyone() throws Exception {
        User moderator = createUser(Role.MODERATOR);
        User admin = createUser(Role.ADMIN);
        String mine = idOf(post(local, regionRoom, "mine"));
        String theirs = idOf(post(local, regionRoom, "theirs"));
        String adminTarget = idOf(post(local, regionRoom, "for admin"));

        delete(foreigner, regionRoom, theirs).andExpect(status().isForbidden());
        delete(local, regionRoom, mine).andExpect(status().isNoContent());
        delete(local, regionRoom, mine).andExpect(status().isNotFound());
        delete(moderator, regionRoom, theirs).andExpect(status().isNoContent());
        delete(admin, regionRoom, adminTarget).andExpect(status().isNoContent());

        list(regionRoom, "").andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.hasMore").value(false));
        edit(local, regionRoom, mine, "undelete").andExpect(status().isNotFound());
    }

    @Test
    void deletedMessagesNeverReachTheClient() throws Exception {
        String id = idOf(post(local, regionRoom, "secret text"));
        delete(local, regionRoom, id).andExpect(status().isNoContent());

        list(regionRoom, "").andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/api/rooms/" + regionRoom.getId() + "/messages").header(HttpHeaders.AUTHORIZATION, bearer(foreigner)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(not(containsString("secret text"))));
    }

    // --- helpers -------------------------------------------------------------------------

    private ResultActions post(User user, ChatRoom room, String content) throws Exception {
        return mvc.perform(MockMvcRequestBuilders
                .post("/api/rooms/" + room.getId() + "/messages")
                .header(HttpHeaders.AUTHORIZATION, bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + content + "\"}"));
    }

    private ResultActions edit(User user, ChatRoom room, String messageId, String content) throws Exception {
        return mvc.perform(patch("/api/rooms/" + room.getId() + "/messages/" + messageId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + content + "\"}"));
    }

    private ResultActions delete(User user, ChatRoom room, String messageId) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.delete("/api/rooms/" + room.getId() + "/messages/" + messageId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions list(ChatRoom room, String query) throws Exception {
        return mvc.perform(get("/api/rooms/" + room.getId() + "/messages" + (query.isEmpty() ? "" : "?" + query))
                .header(HttpHeaders.AUTHORIZATION, bearer(foreigner)));
    }

    private String idOf(ResultActions result) throws Exception {
        return String.valueOf((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
    }
}
