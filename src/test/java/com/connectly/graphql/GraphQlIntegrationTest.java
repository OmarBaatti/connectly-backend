package com.connectly.graphql;

import com.connectly.chat.Category;
import com.connectly.chat.CategoryRepository;
import com.connectly.chat.ChatRoom;
import com.connectly.chat.ChatRoomRepository;
import com.connectly.chat.CountryChatRoom;
import com.connectly.chat.GlobalChatRoom;
import com.connectly.chat.InterestChatRoom;
import com.connectly.chat.RegionChatRoom;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GraphQlIntegrationTest extends IntegrationTestBase {

    @Autowired
    JsonMapper json;
    @Autowired
    CountryRepository countryRepository;
    @Autowired
    RegionRepository regionRepository;
    @Autowired
    ChatRoomRepository roomRepository;
    @Autowired
    CategoryRepository categoryRepository;
    @Autowired
    MuteRepository muteRepository;

    Country testland, yonder;
    Region north;
    ChatRoom global, countryRoom, northRoom, interestRoom;
    User local, foreigner, viewer;

    @BeforeEach
    void setUp() {
        testland = countryRepository.save(new Country("ZZ", "ZZGql Land", "Testlander", "http://flag/zz.png", 0.0, 0.0));
        yonder = countryRepository.save(new Country("YY", "ZZGql Yonder", "Yonderian", null, 0.0, 0.0));
        north = regionRepository.save(new Region("ZZGql North", testland));
        Category books = categoryRepository.save(new Category("ZZGql Books", "books"));
        global = roomRepository.save(new GlobalChatRoom("ZZGql Global"));
        countryRoom = roomRepository.save(new CountryChatRoom(testland));
        northRoom = roomRepository.save(new RegionChatRoom(north));
        interestRoom = roomRepository.save(new InterestChatRoom(books, testland));

        local = createUser(Role.USER);
        locate(local, LocationMode.SHIFTED, testland, north);
        foreigner = createUser(Role.USER);
        locate(foreigner, LocationMode.SHIFTED, yonder, null);
        viewer = createUser(Role.USER);
        local.setUsername("zzgql_local");
        userRepository.saveAndFlush(local);
    }

    // --- access ----------------------------------------------------------------------------

    @Test
    void theEndpointNeedsAToken() throws Exception {
        mvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON).content("{\"query\":\"{ me { id } }\"}"))
                .andExpect(status().isUnauthorized());
    }

    // --- queries ---------------------------------------------------------------------------

    @Test
    void meReturnsPrivateDetailsAndLoadsStatsOnlyWhenAsked() throws Exception {
        gql(local, "{ me { id username email role registeredAt stats { roomMessages friends favoriteRooms { name } } } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.me.username").value("zzgql_local"))
                .andExpect(jsonPath("$.data.me.email").value(local.getEmail()))
                .andExpect(jsonPath("$.data.me.role").value("USER"))
                .andExpect(jsonPath("$.data.me.registeredAt").value(containsString("T")))
                .andExpect(jsonPath("$.data.me.stats.roomMessages").value(0))
                .andExpect(jsonPath("$.data.me.stats.favoriteRooms").value(empty()));
    }

    @Test
    void roomsOfEveryKindComeBackThroughOneInterfaceWithTheirOwnFields() throws Exception {
        String query = """
                query Rooms($text: String) {
                  rooms(text: $text, size: 20) {
                    totalElements
                    content {
                      __typename id name type messageCount
                      ... on CountryRoom { country { code name flagUrl } }
                      ... on RegionRoom { regionName country { code } }
                      ... on InterestRoom { categoryName country { code } }
                    }
                  }
                }""";

        gql(viewer, query, Map.of("text", "ZZGql"))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.rooms.totalElements").value(4))
                .andExpect(jsonPath("$.data.rooms.content[*].__typename")
                        .value(containsInAnyOrderStrings("GlobalRoom", "CountryRoom", "RegionRoom", "InterestRoom")))
                .andExpect(jsonPath("$.data.rooms.content[?(@.__typename == 'RegionRoom')].regionName").value(contains("ZZGql North")))
                .andExpect(jsonPath("$.data.rooms.content[?(@.__typename == 'RegionRoom')].country.code").value(contains("ZZ")))
                .andExpect(jsonPath("$.data.rooms.content[?(@.__typename == 'CountryRoom')].country.flagUrl").value(contains("http://flag/zz.png")))
                .andExpect(jsonPath("$.data.rooms.content[?(@.__typename == 'InterestRoom')].categoryName").value(contains("ZZGql Books")))
                .andExpect(jsonPath("$.data.rooms.content[?(@.__typename == 'GlobalRoom')].type").value(contains("GLOBAL")));
    }

    @Test
    void roomFiltersMatchTheRestApiAndArgumentsAreChecked() throws Exception {
        gql(viewer, "{ rooms(text: \"ZZGql\", type: REGION, countryCode: \"zz\") { totalElements content { name } } }")
                .andExpect(jsonPath("$.data.rooms.totalElements").value(1))
                .andExpect(jsonPath("$.data.rooms.content[0].name").value("ZZGql North"));
        gql(viewer, "{ rooms(size: 101) { totalElements } }")
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.errors[0].message").value("size must be between 1 and 100"));
        gql(viewer, "{ rooms(countryCode: \"ABC\") { totalElements } }")
                .andExpect(jsonPath("$.errors[0].message").value("countryCode must be a 2-letter country code"));
        gql(viewer, "{ rooms(type: NOPE) { totalElements } }")
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("ValidationError"));
    }

    @Test
    void aRoomAndItsMessagesWithBadgesReactionsAndCursorPagingInOneRequest() throws Exception {
        Long first = idOf(restPost(local, northRoom, "first"));
        restPost(foreigner, northRoom, "second");
        restPost(local, northRoom, "third");
        gql(viewer, "mutation($e: String!) { reactToMessage(roomId: " + northRoom.getId() + ", messageId: " + first + ", emoji: $e) { emoji } }",
                Map.of("e", "👍")).andExpect(jsonPath("$.errors").doesNotExist());

        String query = """
                query Room($id: ID!, $before: ID) {
                  room(id: $id) {
                    __typename name messageCount
                    ... on RegionRoom {
                      messages(size: 2, before: $before) {
                        hasMore nextBefore
                        content { id content author { username badge { type label } } reactions { emoji count reactedByMe } }
                      }
                    }
                  }
                }""";

        String page1 = gql(viewer, query, Map.of("id", northRoom.getId().toString()))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.room.__typename").value("RegionRoom"))
                .andExpect(jsonPath("$.data.room.messageCount").value(3))
                .andExpect(jsonPath("$.data.room.messages.content[*].content").value(contains("third", "second")))
                .andExpect(jsonPath("$.data.room.messages.content[0].author.badge.type").value("LOCAL"))
                .andExpect(jsonPath("$.data.room.messages.content[1].author.badge.label").value("Foreigner"))
                .andExpect(jsonPath("$.data.room.messages.hasMore").value(true))
                .andReturn().getResponse().getContentAsString();
        String nextBefore = com.jayway.jsonpath.JsonPath.read(page1, "$.data.room.messages.nextBefore");

        gql(viewer, query, Map.of("id", northRoom.getId().toString(), "before", nextBefore))
                .andExpect(jsonPath("$.data.room.messages.content[*].content").value(contains("first")))
                .andExpect(jsonPath("$.data.room.messages.content[0].reactions[0].count").value(1))
                .andExpect(jsonPath("$.data.room.messages.hasMore").value(false))
                .andExpect(jsonPath("$.data.room.messages.nextBefore").value(nullValue()));
    }

    @Test
    void anUnknownRoomIsNullNotAnError() throws Exception {
        gql(viewer, "{ room(id: 999999999) { name } }")
                .andExpect(jsonPath("$.data.room").value(nullValue()))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void publicProfilesFollowThePrivacyModeAndHaveNoPrivateFields() throws Exception {
        gql(viewer, "{ user(id: " + local.getId() + ") { username firstName role location { mode countryName regionName latitude } } }")
                .andExpect(jsonPath("$.data.user.username").value("zzgql_local"))
                .andExpect(jsonPath("$.data.user.location.mode").value("SHIFTED"))
                .andExpect(jsonPath("$.data.user.location.countryName").value("ZZGql Land"));
        // The schema simply has no email field on User, so asking for it is rejected before running.
        gql(viewer, "{ user(id: " + local.getId() + ") { email } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("ValidationError"))
                .andExpect(content().string(not(containsString(local.getEmail()))));
        gql(viewer, "{ user(id: 999999999) { username } }")
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("NOT_FOUND"))
                .andExpect(jsonPath("$.errors[0].extensions.status").value(404));
    }

    @Test
    void searchReturnsAUnionOfPeopleAndRooms() throws Exception {
        String query = """
                query($t: String!) {
                  search(text: $t, limit: 5) {
                    __typename
                    ... on UserHit { username }
                    ... on Room { name }
                  }
                }""";

        gql(viewer, query, Map.of("t", "zzgql"))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.search[?(@.__typename == 'UserHit')].username").value(contains("zzgql_local")))
                .andExpect(jsonPath("$.data.search[?(@.__typename == 'RegionRoom')].name").value(contains("ZZGql North")))
                .andExpect(jsonPath("$.data.search[?(@.__typename == 'GlobalRoom')].name").value(contains("ZZGql Global")));
        gql(viewer, query, Map.of("t", "%")).andExpect(jsonPath("$.data.search").value(empty()));
        gql(viewer, query, Map.of("t", "   ")).andExpect(jsonPath("$.errors[0].message").value("text must be 1-50 characters"));
    }

    @Test
    void categoriesAndStatisticsAreAvailableToo() throws Exception {
        restPost(local, northRoom, "stats");
        gql(viewer, "{ categories { name roomId } }")
                .andExpect(jsonPath("$.data.categories[*].name").value(hasItem("ZZGql Books")));
        gql(viewer, "{ topRooms(days: 7, type: REGION, limit: 100) { name messages authors type } }")
                .andExpect(jsonPath("$.data.topRooms[?(@.name == 'ZZGql North')].messages").value(contains(1)))
                .andExpect(jsonPath("$.data.topRooms[?(@.name == 'ZZGql North')].type").value(contains("REGION")));
        gql(viewer, "{ roomActivity(roomId: " + northRoom.getId() + ", days: 3) { date messages authors } }")
                .andExpect(jsonPath("$.data.roomActivity.length()").value(3))
                .andExpect(jsonPath("$.data.roomActivity[2].messages").value(1));
        gql(viewer, "{ topRooms(days: 0) { id } }").andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"));
    }

    // --- mutations -------------------------------------------------------------------------

    @Test
    void postingReturnsTheMessageWithItsBadgeAndIsValidatedLikeRest() throws Exception {
        String mutation = "mutation($input: PostMessageInput!) { postMessage(input: $input) { id roomId content author { username badge { label } } } }";

        gql(local, mutation, Map.of("input", Map.of("roomId", northRoom.getId().toString(), "content", "  hello  ")))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.postMessage.content").value("hello"))
                .andExpect(jsonPath("$.data.postMessage.author.badge.label").value("Local"));

        gql(local, mutation, Map.of("input", Map.of("roomId", northRoom.getId().toString(), "content", "   ")))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.errors[0].message").value("Validation failed"))
                .andExpect(jsonPath("$.errors[0].extensions.violations[0].field").value("content"));
        gql(local, mutation, Map.of("input", Map.of("roomId", "999999999", "content", "x")))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("NOT_FOUND"))
                .andExpect(jsonPath("$.errors[0].message").value("Room not found"));
        // A missing required field never reaches the code: GraphQL rejects it on type grounds.
        gql(local, mutation, Map.of("input", Map.of("content", "x")))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("ValidationError"));
    }

    @Test
    void aBatchMutationPostsSeveralMessagesAndHasABound() throws Exception {
        String mutation = "mutation($input: [PostMessageInput!]!) { postMessages(input: $input) { content roomId } }";
        List<Map<String, String>> three = List.of(
                Map.of("roomId", northRoom.getId().toString(), "content", "one"),
                Map.of("roomId", global.getId().toString(), "content", "two"),
                Map.of("roomId", countryRoom.getId().toString(), "content", "three"));

        gql(local, mutation, Map.of("input", three))
                .andExpect(jsonPath("$.data.postMessages[*].content").value(contains("one", "two", "three")));
        gql(local, mutation, Map.of("input", java.util.Collections.nCopies(11, three.get(0))))
                .andExpect(jsonPath("$.errors[0].message").value("input must contain between 1 and 10 messages"));
        gql(local, mutation, Map.of("input", List.of()))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"));
    }

    @Test
    void ownershipMutesAndDeletionWorkExactlyAsInRest() throws Exception {
        Long id = idOf(restPost(local, northRoom, "mine"));
        String edit = "mutation { editMessage(roomId: " + northRoom.getId() + ", messageId: " + id + ", content: \"changed\") { content editedAt } }";

        gql(foreigner, edit).andExpect(jsonPath("$.errors[0].extensions.classification").value("FORBIDDEN"))
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        gql(local, edit).andExpect(jsonPath("$.data.editMessage.content").value("changed"))
                .andExpect(jsonPath("$.data.editMessage.editedAt").isNotEmpty());

        User moderator = createUser(Role.MODERATOR);
        muteRepository.saveAndFlush(new Mute(local, moderator, "calm", Instant.now().plus(Duration.ofHours(1))));
        gql(local, "mutation { postMessage(input: {roomId: " + northRoom.getId() + ", content: \"x\"}) { id } }")
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("FORBIDDEN"))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("You are muted until")));
        muteRepository.deleteAll();

        String delete = "mutation { deleteMessage(roomId: " + northRoom.getId() + ", messageId: " + id + ") }";
        gql(foreigner, delete).andExpect(jsonPath("$.errors[0].extensions.classification").value("FORBIDDEN"));
        gql(moderator, delete).andExpect(jsonPath("$.data.deleteMessage").value(id.toString()));
        gql(local, delete).andExpect(jsonPath("$.errors[0].extensions.classification").value("NOT_FOUND"));
    }

    @Test
    void reactionsAreCheckedAgainstTheAllowedList() throws Exception {
        Long id = idOf(restPost(local, northRoom, "react"));
        String mutation = "mutation($e: String!) { reactToMessage(roomId: " + northRoom.getId() + ", messageId: " + id + ", emoji: $e) { emoji count reactedByMe } }";

        gql(viewer, mutation, Map.of("e", "🔥"))
                .andExpect(jsonPath("$.data.reactToMessage[0].count").value(1))
                .andExpect(jsonPath("$.data.reactToMessage[0].reactedByMe").value(true));
        gql(viewer, mutation, Map.of("e", "😀"))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"));
        gql(viewer, "mutation { removeReaction(roomId: " + northRoom.getId() + ", messageId: " + id + ", emoji: \"🔥\") { emoji } }")
                .andExpect(jsonPath("$.data.removeReaction").value(empty()));
    }

    @Test
    void updatingTheProfileKeepsOmittedFieldsAndReportsConflicts() throws Exception {
        String mutation = "mutation($input: UpdateProfileInput!) { updateProfile(input: $input) { username firstName lastName } }";

        gql(viewer, mutation, Map.of("input", Map.of("firstName", "  Neo ")))
                .andExpect(jsonPath("$.data.updateProfile.firstName").value("Neo"))
                .andExpect(jsonPath("$.data.updateProfile.lastName").value(viewer.getLastName()));
        gql(viewer, mutation, Map.of("input", Map.of("username", "ZZGQL_LOCAL")))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.errors[0].extensions.code").value("CONFLICT"))
                .andExpect(jsonPath("$.errors[0].extensions.status").value(409));
        gql(viewer, mutation, Map.of("input", Map.of("username", "no spaces!")))
                .andExpect(jsonPath("$.errors[0].extensions.violations[0].field").value("username"));
    }

    // --- limits ----------------------------------------------------------------------------

    @Test
    void overlyDeepQueriesAreRefusedBeforeTheyRun() throws Exception {
        // Eleven levels deep: __schema > types > fields > type > ofType (x6) > name.
        String[] path = {"__schema", "types", "fields", "type", "ofType", "ofType", "ofType", "ofType", "ofType", "ofType", "name"};
        StringBuilder query = new StringBuilder("{ ");
        for (int i = 0; i < path.length; i++) {
            query.append(path[i]);
            if (i < path.length - 1) {
                query.append(" { ");
            }
        }
        query.append(" }".repeat(path.length));

        gql(viewer, query.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].message").value(containsString("maximum query depth exceeded")));
        gql(viewer, "{ __schema { types { name } } }").andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void aQueryThatRepeatsOneFieldThousandsOfTimesIsRefused() throws Exception {
        // Shallow but wide: the depth limit cannot stop this, the complexity limit does.
        StringBuilder wide = new StringBuilder("{ ");
        for (int i = 0; i < 400; i++) {
            wide.append("a").append(i).append(": me { id } ");
        }
        wide.append("}");

        gql(viewer, wide.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].message").value(containsString("maximum query complexity exceeded")));
        gql(viewer, "{ a: me { id } b: me { username } }").andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void hostileTextInGraphQlArgumentsIsRefusedLikeInRest() throws Exception {
        gql(viewer, "query($t: String!) { search(text: $t) { __typename } }", Map.of("t", "a\u0000b"))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"));
        gql(viewer, "query($t: String) { rooms(text: $t) { totalElements } }", Map.of("t", "x‮y"))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"));
        gql(viewer, "mutation($i: PostMessageInput!) { postMessage(input: $i) { id } }",
                Map.of("i", Map.of("roomId", global.getId().toString(), "content", "nul\u0000byte")))
                .andExpect(jsonPath("$.errors[0].extensions.violations[0].field").value("content"));
    }

    // --- helpers -------------------------------------------------------------------------

    private ResultActions gql(User user, String query) throws Exception {
        return gql(user, query, Map.of());
    }

    private ResultActions gql(User user, String query, Map<String, Object> variables) throws Exception {
        return call(user, post("/graphql"), json.writeValueAsString(Map.of("query", query, "variables", variables)));
    }

    private ResultActions restPost(User author, ChatRoom room, String text) throws Exception {
        return call(author, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/rooms/" + room.getId() + "/messages"), "{\"content\":\"" + text + "\"}");
    }

    private Long idOf(ResultActions result) throws Exception {
        return Long.valueOf(read(result, "$.id"));
    }

    private static org.hamcrest.Matcher<Iterable<? extends String>> containsInAnyOrderStrings(String... values) {
        return org.hamcrest.Matchers.containsInAnyOrder(values);
    }
}
