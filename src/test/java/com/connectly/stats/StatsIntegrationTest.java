package com.connectly.stats;

import com.connectly.chat.ChatRoom;
import com.connectly.chat.ChatRoomRepository;
import com.connectly.chat.Conversation;
import com.connectly.chat.DirectMessage;
import com.connectly.chat.GlobalChatRoom;
import com.connectly.chat.MessageRepository;
import com.connectly.chat.Reaction;
import com.connectly.chat.ReactionRepository;
import com.connectly.chat.RoomMessage;
import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import com.connectly.moderation.Ban;
import com.connectly.moderation.BanRepository;
import com.connectly.social.Friendship;
import com.connectly.social.FriendshipRepository;
import com.connectly.social.FriendshipStatus;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.LocationMode;
import com.connectly.user.Role;
import com.connectly.user.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StatsIntegrationTest extends IntegrationTestBase {

    private static final String THUMBS_UP = "👍";
    private static final String FIRE = "🔥";

    @Autowired
    ChatRoomRepository roomRepository;
    @Autowired
    MessageRepository messageRepository;
    @Autowired
    ReactionRepository reactionRepository;
    @Autowired
    FriendshipRepository friendshipRepository;
    @Autowired
    CountryRepository countryRepository;
    @Autowired
    BanRepository banRepository;
    @Autowired
    EntityManager entityManager;

    User viewer, ann, ben, cat;
    ChatRoom roomA, roomB, roomC;

    @BeforeEach
    void setUp() {
        viewer = createUser(Role.USER);
        ann = createUser(Role.USER);
        ben = createUser(Role.USER);
        cat = createUser(Role.USER);
        roomA = roomRepository.save(new GlobalChatRoom("Stats room A"));
        roomB = roomRepository.save(new GlobalChatRoom("Stats room B"));
        roomC = roomRepository.save(new GlobalChatRoom("Stats room C"));
    }

    // --- rooms ---------------------------------------------------------------------------

    @Test
    void topRoomsRankByMessagesInTheWindowAndCountDistinctAuthors() throws Exception {
        msg(roomA, ann, hoursAgo(1));
        msg(roomA, ann, hoursAgo(2));
        msg(roomA, ben, hoursAgo(3));
        msg(roomB, ann, hoursAgo(1));
        deleted(roomB, ben, hoursAgo(1));
        msg(roomC, ann, daysAgo(10));
        msg(roomC, ben, daysAgo(11));

        String week = call(viewer, get("/api/stats/rooms/top").param("limit", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + roomA.getId() + ")].messages").value(contains(3)))
                .andExpect(jsonPath("$[?(@.id == " + roomA.getId() + ")].authors").value(contains(2)))
                .andExpect(jsonPath("$[?(@.id == " + roomA.getId() + ")].type").value(contains("GLOBAL")))
                .andExpect(jsonPath("$[?(@.id == " + roomB.getId() + ")].messages").value(contains(1)))
                .andExpect(jsonPath("$[?(@.id == " + roomB.getId() + ")].authors").value(contains(1)))
                .andExpect(jsonPath("$[?(@.id == " + roomC.getId() + ")]").isEmpty())
                .andReturn().getResponse().getContentAsString();
        assertThat(week.indexOf("\"id\":" + roomA.getId() + ",")).isLessThan(week.indexOf("\"id\":" + roomB.getId() + ","));

        call(viewer, get("/api/stats/rooms/top").param("days", "30").param("limit", "100"))
                .andExpect(jsonPath("$[?(@.id == " + roomC.getId() + ")].messages").value(contains(2)));
        call(viewer, get("/api/stats/rooms/top").param("limit", "1")).andExpect(jsonPath("$", hasSize(1)));
        call(viewer, get("/api/stats/rooms/top").param("type", "COUNTRY").param("limit", "100"))
                .andExpect(jsonPath("$[?(@.id == " + roomA.getId() + ")]").isEmpty());
        call(viewer, get("/api/stats/rooms/top").param("type", "GLOBAL").param("limit", "100"))
                .andExpect(jsonPath("$[?(@.id == " + roomA.getId() + ")]").isNotEmpty());
    }

    @Test
    void roomActivityIsADailySeriesWithoutGaps() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        msg(roomA, ann, Instant.now());
        msg(roomA, ben, Instant.now());
        msg(roomA, ann, daysAgo(2));
        deleted(roomA, cat, Instant.now());

        call(viewer, get("/api/stats/rooms/" + roomA.getId() + "/activity").param("days", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].date").value(today.minusDays(2).toString()))
                .andExpect(jsonPath("$[0].messages").value(1))
                .andExpect(jsonPath("$[1].date").value(today.minusDays(1).toString()))
                .andExpect(jsonPath("$[1].messages").value(0))
                .andExpect(jsonPath("$[1].authors").value(0))
                .andExpect(jsonPath("$[2].date").value(today.toString()))
                .andExpect(jsonPath("$[2].messages").value(2))
                .andExpect(jsonPath("$[2].authors").value(2));
        call(viewer, get("/api/stats/rooms/" + roomA.getId() + "/activity").param("days", "1"))
                .andExpect(jsonPath("$", hasSize(1)));
        call(viewer, get("/api/stats/rooms/" + roomA.getId() + "/activity"))
                .andExpect(jsonPath("$", hasSize(30)));
        call(viewer, get("/api/stats/rooms/999999999/activity")).andExpect(status().isNotFound());
        call(viewer, get("/api/stats/rooms/" + roomA.getId() + "/activity").param("days", "91")).andExpect(status().isBadRequest());
    }

    // --- people --------------------------------------------------------------------------

    @Test
    void topUsersRankByMessagesAndLeaveOutBannedPeopleAndOldMessages() throws Exception {
        User spammer = createUser(Role.USER);
        for (int i = 0; i < 3; i++) {
            msg(roomA, ann, hoursAgo(i + 1));
        }
        msg(roomB, ann, hoursAgo(1));
        msg(roomA, ben, hoursAgo(1));
        msg(roomC, cat, daysAgo(20));
        for (int i = 0; i < 6; i++) {
            msg(roomA, spammer, hoursAgo(1));
        }
        banRepository.saveAndFlush(new Ban(spammer, createUser(Role.MODERATOR), "spam"));

        String body = call(viewer, get("/api/stats/users/top").param("limit", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + ann.getId() + ")].messages").value(contains(4)))
                .andExpect(jsonPath("$[?(@.id == " + ann.getId() + ")].rooms").value(contains(2)))
                .andExpect(jsonPath("$[?(@.id == " + ben.getId() + ")].messages").value(contains(1)))
                .andExpect(jsonPath("$[?(@.id == " + cat.getId() + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.id == " + spammer.getId() + ")]").isEmpty())
                .andReturn().getResponse().getContentAsString();
        assertThat(body.indexOf("\"id\":" + ann.getId() + ",")).isLessThan(body.indexOf("\"id\":" + ben.getId() + ","));

        call(viewer, get("/api/stats/users/top").param("days", "30").param("limit", "100"))
                .andExpect(jsonPath("$[?(@.id == " + cat.getId() + ")].messages").value(contains(1)));
        call(viewer, get("/api/stats/users/top").param("limit", "1")).andExpect(jsonPath("$", hasSize(1)));
        call(viewer, get("/api/stats/users/top").param("limit", "0")).andExpect(status().isBadRequest());
    }

    @Test
    void countryStatsCountOnlyUsersWhoShowALocationAndMessagesInTheCountryChat() throws Exception {
        Country zz = countryRepository.save(new Country("ZZ", "Statsland", "Statsian", null, 0.0, 0.0));
        Country yy = countryRepository.save(new Country("YY", "Quietland", "Quietian", null, 0.0, 0.0));
        countryRepository.save(new Country("XX", "Emptyland", "Emptian", null, 0.0, 0.0));
        locate(ann, LocationMode.SHIFTED, zz, null);
        locate(ben, LocationMode.REGION_ONLY, zz, null);
        locate(cat, LocationMode.ANONYMOUS, zz, null);
        locate(viewer, LocationMode.SHIFTED, yy, null);
        ChatRoom zzRoom = roomRepository.save(new com.connectly.chat.CountryChatRoom(zz));
        msg(zzRoom, ann, hoursAgo(1));
        msg(zzRoom, ben, hoursAgo(1));
        deleted(zzRoom, ann, hoursAgo(1));

        String body = call(viewer, get("/api/stats/countries").param("limit", "250"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'ZZ')].users").value(contains(2)))
                .andExpect(jsonPath("$[?(@.code == 'ZZ')].messages").value(contains(2)))
                .andExpect(jsonPath("$[?(@.code == 'YY')].users").value(contains(1)))
                .andExpect(jsonPath("$[?(@.code == 'YY')].messages").value(contains(0)))
                .andExpect(jsonPath("$[?(@.code == 'XX')]").isEmpty())
                .andReturn().getResponse().getContentAsString();
        assertThat(body.indexOf("\"code\":\"ZZ\"")).isLessThan(body.indexOf("\"code\":\"YY\""));
        call(viewer, get("/api/stats/countries").param("limit", "0")).andExpect(status().isBadRequest());
    }

    @Test
    void myStatsSummariseOnlyMyOwnActivity() throws Exception {
        RoomMessage first = msg(roomA, ann, daysAgo(5));
        msg(roomA, ann, hoursAgo(2));
        RoomMessage popular = msg(roomB, ann, hoursAgo(1));
        deleted(roomB, ann, hoursAgo(1));
        msg(roomA, ben, hoursAgo(1));

        Conversation conversation = entityManager.merge(new Conversation(
                ann.getId() < ben.getId() ? ann : ben, ann.getId() < ben.getId() ? ben : ann));
        entityManager.persist(new DirectMessage(ann, "hi ben", conversation));
        entityManager.persist(new DirectMessage(ben, "hi ann", conversation));

        reactionRepository.save(new Reaction(popular, ben, THUMBS_UP));
        reactionRepository.save(new Reaction(popular, cat, THUMBS_UP));
        reactionRepository.save(new Reaction(first, ben, FIRE));
        reactionRepository.save(new Reaction(first, ann, FIRE));
        reactionRepository.saveAndFlush(new Reaction(first, ann, THUMBS_UP));

        Friendship friendship = new Friendship(ann, ben);
        friendship.setStatus(FriendshipStatus.ACCEPTED);
        friendshipRepository.saveAndFlush(friendship);
        friendshipRepository.saveAndFlush(new Friendship(ann, cat));   // pending: does not count

        call(ann, get("/api/stats/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomMessages").value(3))
                .andExpect(jsonPath("$.directMessages").value(1))
                .andExpect(jsonPath("$.reactionsGiven").value(2))
                .andExpect(jsonPath("$.reactionsReceived").value(5))
                .andExpect(jsonPath("$.friends").value(1))
                .andExpect(jsonPath("$.firstMessageAt").isNotEmpty())
                .andExpect(jsonPath("$.favoriteRooms[0].id").value(roomA.getId().intValue()))
                .andExpect(jsonPath("$.favoriteRooms[0].messages").value(2))
                .andExpect(jsonPath("$.reactionsReceivedByEmoji[0].count").value(3))
                .andExpect(jsonPath("$.reactionsReceivedByEmoji[1].count").value(2));

        call(cat, get("/api/stats/me"))
                .andExpect(jsonPath("$.roomMessages").value(0))
                .andExpect(jsonPath("$.firstMessageAt").value(nullValue()))
                .andExpect(jsonPath("$.favoriteRooms", hasSize(0)))
                .andExpect(jsonPath("$.reactionsGiven").value(1));
    }

    // --- staff ---------------------------------------------------------------------------

    @Test
    void moderationDashboardTracksTheBacklogSanctionsAndWorkload() throws Exception {
        User moderator = createUser(Role.MODERATOR);
        User offender = createUser(Role.USER);
        RoomMessage m1 = msg(roomA, offender, hoursAgo(5));
        RoomMessage m2 = msg(roomB, offender, hoursAgo(5));
        RoomMessage m3 = msg(roomC, ben, hoursAgo(5));
        ResultActions before = call(moderator, get("/api/moderation/stats")).andExpect(status().isOk());

        String r1 = read(call(ann, post("/api/rooms/" + roomA.getId() + "/messages/" + m1.getId() + "/reports"), "{\"reason\":\"a\"}"), "$.id");
        call(ann, post("/api/rooms/" + roomB.getId() + "/messages/" + m2.getId() + "/reports"), "{\"reason\":\"b\"}");
        call(ann, post("/api/rooms/" + roomC.getId() + "/messages/" + m3.getId() + "/reports"), "{\"reason\":\"c\"}");
        call(moderator, post("/api/moderation/reports/" + r1 + "/dismiss")).andExpect(status().isOk());
        call(moderator, post("/api/moderation/users/" + cat.getId() + "/mutes"), "{\"durationMinutes\":30}").andExpect(status().isCreated());
        call(moderator, post("/api/moderation/users/" + ben.getId() + "/ban")).andExpect(status().isCreated());
        entityManager.flush();

        ResultActions after = call(moderator, get("/api/moderation/stats")).andExpect(status().isOk());
        assertThat(num(after, "$.openReports") - num(before, "$.openReports")).isEqualTo(2);
        assertThat(num(after, "$.reportsOpenedLast7Days") - num(before, "$.reportsOpenedLast7Days")).isEqualTo(3);
        assertThat(num(after, "$.reportsClosedLast7Days") - num(before, "$.reportsClosedLast7Days")).isEqualTo(1);
        assertThat(num(after, "$.activeMutes") - num(before, "$.activeMutes")).isEqualTo(1);
        assertThat(num(after, "$.activeBans") - num(before, "$.activeBans")).isEqualTo(1);
        assertThat(num(after, "$.mutesLast7Days") - num(before, "$.mutesLast7Days")).isEqualTo(1);
        assertThat(num(after, "$.bansLast7Days") - num(before, "$.bansLast7Days")).isEqualTo(1);
        after.andExpect(jsonPath("$.oldestOpenReportAt").isNotEmpty())
                .andExpect(jsonPath("$.averageResolutionHours").isNumber())
                .andExpect(jsonPath("$.mostReportedUsers[?(@.id == " + offender.getId() + ")].openReports").value(contains(1)))
                .andExpect(jsonPath("$.workloadLast30Days[?(@.id == " + moderator.getId() + ")].reportsClosed").value(contains(1)));
    }

    @Test
    void adminOverviewReportsTotalsAndAThirtyDaySeries() throws Exception {
        User admin = createUser(Role.ADMIN);
        ResultActions before = call(admin, get("/api/admin/stats")).andExpect(status().isOk());

        User extraMod = createUser(Role.MODERATOR);
        User extraUser = createUser(Role.USER);
        locate(extraUser, LocationMode.SHIFTED, null, null);
        msg(roomA, extraUser, Instant.now());
        msg(roomA, extraUser, hoursAgo(30));
        entityManager.persist(new DirectMessage(extraUser, "dm",
                entityManager.merge(new Conversation(
                        extraUser.getId() < extraMod.getId() ? extraUser : extraMod,
                        extraUser.getId() < extraMod.getId() ? extraMod : extraUser))));
        entityManager.flush();

        ResultActions after = call(admin, get("/api/admin/stats")).andExpect(status().isOk());
        assertThat(num(after, "$.totalUsers") - num(before, "$.totalUsers")).isEqualTo(2);
        assertThat(num(after, "$.newUsersLast7Days") - num(before, "$.newUsersLast7Days")).isEqualTo(2);
        assertThat(num(after, "$.usersByRole.MODERATOR") - num(before, "$.usersByRole.MODERATOR")).isEqualTo(1);
        assertThat(num(after, "$.usersByRole.USER") - num(before, "$.usersByRole.USER")).isEqualTo(1);
        assertThat(num(after, "$.usersByLocationMode.SHIFTED") - num(before, "$.usersByLocationMode.SHIFTED")).isEqualTo(1);
        assertThat(num(after, "$.usersByLocationMode.ANONYMOUS") - num(before, "$.usersByLocationMode.ANONYMOUS")).isEqualTo(1);
        assertThat(num(after, "$.roomMessages") - num(before, "$.roomMessages")).isEqualTo(2);
        assertThat(num(after, "$.directMessages") - num(before, "$.directMessages")).isEqualTo(1);
        assertThat(num(after, "$.messagesLast24Hours") - num(before, "$.messagesLast24Hours")).isEqualTo(2);
        assertThat(num(after, "$.messagesLast7Days") - num(before, "$.messagesLast7Days")).isEqualTo(3);
        assertThat(num(after, "$.conversations") - num(before, "$.conversations")).isEqualTo(1);

        after.andExpect(jsonPath("$.newUsersPerDay", hasSize(30)))
                .andExpect(jsonPath("$.messagesPerDay", hasSize(30)))
                .andExpect(jsonPath("$.newUsersPerDay[29].date").value(LocalDate.now(ZoneOffset.UTC).toString()))
                .andExpect(jsonPath("$.usersByRole.ADMIN").isNumber());
        assertThat(num(after, "$.newUsersPerDay[29].count") - num(before, "$.newUsersPerDay[29].count")).isEqualTo(2);
    }

    @Test
    void staffDashboardsAreClosedToEveryoneElse() throws Exception {
        User moderator = createUser(Role.MODERATOR);

        call(viewer, get("/api/moderation/stats")).andExpect(status().isForbidden());
        call(viewer, get("/api/admin/stats")).andExpect(status().isForbidden());
        call(moderator, get("/api/moderation/stats")).andExpect(status().isOk());
        call(moderator, get("/api/admin/stats")).andExpect(status().isForbidden());
        for (String path : List.of("/api/stats/me", "/api/stats/rooms/top", "/api/stats/users/top", "/api/stats/countries",
                "/api/moderation/stats", "/api/admin/stats")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    // --- helpers -------------------------------------------------------------------------

    private RoomMessage msg(ChatRoom room, User author, Instant at) {
        RoomMessage message = new RoomMessage(author, "stats message", room);
        message.setCreatedAt(at);
        messageRepository.saveAndFlush(message);
        return message;
    }

    private void deleted(ChatRoom room, User author, Instant at) {
        RoomMessage message = new RoomMessage(author, "deleted message", room);
        message.setCreatedAt(at);
        message.setDeleted(true);
        messageRepository.saveAndFlush(message);
    }

    private Instant hoursAgo(int hours) {
        return Instant.now().minus(Duration.ofHours(hours));
    }

    private Instant daysAgo(int days) {
        return Instant.now().minus(Duration.ofDays(days));
    }

    private long num(ResultActions result, String path) throws Exception {
        return Long.parseLong(read(result, path));
    }
}
