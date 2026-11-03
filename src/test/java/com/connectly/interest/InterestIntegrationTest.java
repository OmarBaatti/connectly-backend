package com.connectly.interest;

import com.connectly.chat.Category;
import com.connectly.chat.CategoryRepository;
import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import com.connectly.geo.Region;
import com.connectly.geo.RegionRepository;
import com.connectly.presence.PresenceService;
import com.connectly.social.Friendship;
import com.connectly.social.FriendshipRepository;
import com.connectly.social.FriendshipStatus;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.LocationMode;
import com.connectly.user.Role;
import com.connectly.user.User;
import com.connectly.user.UserLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Interests, and the people filters that combine: place, distance, interests, friends, online. People are put in a
 * remote corner of the Pacific and found by a name made up for the test, so people already in the database cannot show up.
 */
class InterestIntegrationTest extends IntegrationTestBase {

    @Autowired
    CategoryRepository categories;
    @Autowired
    CountryRepository countries;
    @Autowired
    RegionRepository regions;
    @Autowired
    FriendshipRepository friendships;
    @Autowired
    PresenceService presence;

    Category chess;
    Category hiking;
    Category cooking;
    User viewer;
    User near;      // about 11 km away, plays chess, in Zonia North
    User mid;       // about 111 km away, hikes, in Zonia South
    User far;       // about 1,100 km away, chess and hiking, in Wideland
    User hidden;    // no shared position

    @BeforeEach
    void setUp() {
        chess = categories.save(new Category("ZZ Chess", "x"));
        hiking = categories.save(new Category("ZZ Hiking", "x"));
        cooking = categories.save(new Category("ZZ Cooking", "x"));
        Country zonia = countries.save(new Country("QX", "Zonia", "Zonian", null, 0.0, 0.0));
        Country wideland = countries.save(new Country("QY", "Wideland", "Widelander", null, 0.0, 0.0));
        Region north = regions.save(new Region("Zonia North", zonia, "QX-N"));
        Region south = regions.save(new Region("Zonia South", zonia, "QX-S"));

        viewer = person("zzfviewer");
        near = person("zzfnear");
        mid = person("zzfmid");
        far = person("zzffar");
        hidden = person("zzfhidden");
        place(viewer, 0.0, 0.0, zonia, north);
        place(near, 0.1, 0.0, zonia, north);
        place(mid, 1.0, 0.0, zonia, south);
        place(far, 10.0, 0.0, wideland, null);
        interests(near, chess);
        interests(mid, hiking);
        interests(far, chess, hiking);
    }

    private User person(String username) {
        User user = createUser(Role.USER);
        user.setUsername(username + user.getId());
        return userRepository.saveAndFlush(user);
    }

    private void place(User user, double lat, double lng, Country country, Region region) {
        UserLocation location = userLocationRepository.findByUserId(user.getId()).orElseThrow();
        location.setMode(LocationMode.SHIFTED);
        location.setRealLatitude(lat);
        location.setRealLongitude(lng);
        location.setPublicLatitude(lat);
        location.setPublicLongitude(lng);
        location.setCountry(country);
        location.setRegion(region);
        userLocationRepository.saveAndFlush(location);
    }

    private void interests(User user, Category... subjects) {
        try {
            call(user, put("/api/users/me/interests"), "{\"categoryIds\":" + ids(subjects) + "}").andExpect(status().isOk());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String ids(Category... subjects) {
        return "[" + String.join(",", java.util.Arrays.stream(subjects).map(c -> String.valueOf(c.getId())).toList()) + "]";
    }

    private ResultActions list(String... params) throws Exception {
        var request = get("/api/people").param("q", "zzf");
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return call(viewer, request);
    }

    // --- interests ------------------------------------------------------------------------------

    @Test
    void anInterestListStartsEmptyAndIsReplacedAsAWhole() throws Exception {
        call(hidden, get("/api/users/me/interests")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));

        call(hidden, put("/api/users/me/interests"), "{\"categoryIds\":" + ids(chess, hiking) + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("ZZ Chess", "ZZ Hiking")));
        call(hidden, put("/api/users/me/interests"), "{\"categoryIds\":" + ids(cooking) + "}")
                .andExpect(jsonPath("$", hasSize(1)));
        call(hidden, get("/api/users/me/interests")).andExpect(jsonPath("$[0].name").value("ZZ Cooking"));
        call(hidden, put("/api/users/me/interests"), "{\"categoryIds\":[]}").andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void duplicatesCollapseAndUnknownSubjectsAreRefused() throws Exception {
        call(hidden, put("/api/users/me/interests"), "{\"categoryIds\":[" + chess.getId() + "," + chess.getId() + "]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        call(hidden, put("/api/users/me/interests"), "{\"categoryIds\":[999999999]}").andExpect(status().isBadRequest());
    }

    @Test
    void atMostTenInterestsAreAllowed() throws Exception {
        String eleven = "[" + String.join(",", IntStream.rangeClosed(1, 11).mapToObj(String::valueOf).toList()) + "]";
        call(hidden, put("/api/users/me/interests"), "{\"categoryIds\":" + eleven + "}").andExpect(status().isBadRequest());
    }

    @Test
    void aProfileShowsTheInterestsOfThatPerson() throws Exception {
        call(viewer, get("/api/users/" + far.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interests[*].name", containsInAnyOrder("ZZ Chess", "ZZ Hiking")))
                .andExpect(jsonPath("$.interests[0].id").isNumber());
    }

    @Test
    void deletingASubjectRemovesItFromPeopleWhoChoseIt() throws Exception {
        User admin = createUser(Role.ADMIN);
        Category lonely = categories.save(new Category("ZZ Lonely", "x"));
        call(hidden, put("/api/users/me/interests"), "{\"categoryIds\":" + ids(lonely, chess) + "}").andExpect(status().isOk());

        call(admin, delete("/api/admin/categories/" + lonely.getId())).andExpect(status().isNoContent());

        call(hidden, get("/api/users/me/interests")).andExpect(jsonPath("$[*].name", contains("ZZ Chess")));
    }

    // --- filters --------------------------------------------------------------------------------

    @Test
    void filteringByOneInterestKeepsPeopleWhoShareIt() throws Exception {
        list("interests", String.valueOf(chess.getId()))
                .andExpect(jsonPath("$.content[*].id", containsInAnyOrder(near.getId().intValue(), far.getId().intValue())));
    }

    @Test
    void severalInterestsMatchAnyOfThem() throws Exception {
        list("interests", chess.getId() + "," + hiking.getId())
                .andExpect(jsonPath("$.totalElements").value(3));
        list("interests", String.valueOf(cooking.getId())).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void aDistanceInKilometresKeepsOnlyThoseCloserAndSortsByDistance() throws Exception {
        list("maxDistanceKm", "200")
                .andExpect(jsonPath("$.content[*].id", contains(near.getId().intValue(), mid.getId().intValue())))
                .andExpect(jsonPath("$.content[0].distanceKm").isNumber());
        list("maxDistanceKm", "50").andExpect(jsonPath("$.content[*].id", contains(near.getId().intValue())));
    }

    @Test
    void aCountryAndARegionNarrowTheListWithoutAScope() throws Exception {
        list("countryCode", "QX").andExpect(jsonPath("$.content[*].id", containsInAnyOrder(near.getId().intValue(), mid.getId().intValue())));
        list("countryCode", "qx", "regionCode", "QX-S").andExpect(jsonPath("$.content[*].id", contains(mid.getId().intValue())));
        list("countryCode", "QY").andExpect(jsonPath("$.content[*].id", contains(far.getId().intValue())));
    }

    @Test
    void filtersCombine() throws Exception {
        list("countryCode", "QX", "interests", String.valueOf(chess.getId()))
                .andExpect(jsonPath("$.content[*].id", contains(near.getId().intValue())));
        list("maxDistanceKm", "5000", "interests", String.valueOf(hiking.getId()), "countryCode", "QX")
                .andExpect(jsonPath("$.content[*].id", contains(mid.getId().intValue())));
        list("maxDistanceKm", "50", "interests", String.valueOf(hiking.getId())).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void friendsOnlyAndOnlineOnlyCombineWithTheRest() throws Exception {
        Friendship friendship = new Friendship(viewer, far);
        friendship.setStatus(FriendshipStatus.ACCEPTED);
        friendship.setAcceptedAt(Instant.now());
        friendships.saveAndFlush(friendship);
        presence.touch(near.getId());
        presence.touch(far.getId());

        list("friendsOnly", "true").andExpect(jsonPath("$.content[*].id", contains(far.getId().intValue())));
        // Everyone who made a request in setUp (to set their interests) counts as online; the one who did not does not.
        list("onlineOnly", "true").andExpect(jsonPath("$.content[*].id", containsInAnyOrder(near.getId().intValue(), mid.getId().intValue(), far.getId().intValue())));
        list("onlineOnly", "true", "friendsOnly", "true", "interests", String.valueOf(chess.getId()))
                .andExpect(jsonPath("$.content[*].id", contains(far.getId().intValue())));
    }

    @Test
    void aDistanceFilterNeedsYourOwnLocation() throws Exception {
        User nowhere = person("zzfnowhere");

        call(nowhere, get("/api/people").param("q", "zzf").param("maxDistanceKm", "50")).andExpect(status().isBadRequest());
    }

    @Test
    void badFilterValuesAreRefused() throws Exception {
        list("maxDistanceKm", "0").andExpect(status().isBadRequest());
        list("maxDistanceKm", "999999").andExpect(status().isBadRequest());
        list("countryCode", "ITALY").andExpect(status().isBadRequest());
        list("interests", "1,2,3,4,5,6,7,8,9,10,11").andExpect(status().isBadRequest());
        list("interests", "abc").andExpect(status().isBadRequest());
    }

    @Test
    void theOldScopesStillWork() throws Exception {
        list("scope", "NEARBY", "radiusKm", "200").andExpect(jsonPath("$.content[*].id", contains(near.getId().intValue(), mid.getId().intValue())));
        list("scope", "ZONE", "countryCode", "QY").andExpect(jsonPath("$.content[*].id", contains(far.getId().intValue())));
        list("scope", "ZONE").andExpect(status().isBadRequest());
        // the viewer never lists themselves
        list().andExpect(jsonPath("$.content[*].id", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(viewer.getId().intValue()))));
    }
}
