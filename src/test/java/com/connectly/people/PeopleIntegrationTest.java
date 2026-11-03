package com.connectly.people;

import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import com.connectly.geo.Region;
import com.connectly.geo.RegionRepository;
import com.connectly.moderation.Ban;
import com.connectly.moderation.BanRepository;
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

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The people list. Every test searches for a name made up for it, so people already in the database cannot show up,
 * and places people in a remote corner of the Pacific.
 */
class PeopleIntegrationTest extends IntegrationTestBase {

    @Autowired
    CountryRepository countries;
    @Autowired
    RegionRepository regions;
    @Autowired
    BanRepository bans;
    @Autowired
    FriendshipRepository friendships;
    @Autowired
    PresenceService presence;

    User viewer;
    Country zonia;
    Region north;
    Region south;

    @BeforeEach
    void setUp() {
        viewer = person("zzviewer", "Viewer");
        zonia = countries.save(new Country("QX", "Zonia", "Zonian", null, 0.0, 0.0));
        north = regions.save(new Region("Zonia North", zonia, "QX-N"));
        south = regions.save(new Region("Zonia South", zonia, "QX-S"));
    }

    private User person(String username, String firstName) {
        User user = createUser(Role.USER);
        user.setUsername(username + user.getId());
        user.setFirstName(firstName);
        return userRepository.saveAndFlush(user);
    }

    /** Puts a person somewhere. The real position is the point itself; the shown point is that moved a little. */
    private User place(User user, LocationMode mode, double lat, double lng, Country country, Region region) {
        UserLocation location = userLocationRepository.findByUserId(user.getId()).orElseThrow();
        location.setMode(mode);
        location.setRealLatitude(lat);
        location.setRealLongitude(lng);
        location.setPublicLatitude(lat + 0.01);
        location.setPublicLongitude(lng + 0.01);
        location.setCountry(country);
        location.setRegion(region);
        userLocationRepository.saveAndFlush(location);
        return user;
    }

    private ResultActions list(User as, String... params) throws Exception {
        var request = get("/api/people");
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return call(as, request);
    }

    private void befriend(User a, User b, FriendshipStatus status) {
        Friendship friendship = new Friendship(a, b);
        friendship.setStatus(status);
        if (status == FriendshipStatus.ACCEPTED) {
            friendship.setAcceptedAt(Instant.now());
        }
        friendships.saveAndFlush(friendship);
    }

    @Test
    void searchFindsPeopleByUsernameOrFirstNameIgnoringCase() throws Exception {
        User alpha = person("zzfindalpha", "Gamma");
        person("zzfindbeta", "Delta");

        list(viewer, "q", "ZZFIND").andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        list(viewer, "q", "gamma")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(alpha.getId().intValue()));
        list(viewer, "q", "no such person zz").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void wildcardsInTheSearchAreTreatedAsPlainCharacters() throws Exception {
        person("zzwild", "Percent");

        list(viewer, "q", "%").andExpect(jsonPath("$.content[*].username", not(containsInAnyOrder("zzwild"))));
        list(viewer, "q", "zz_ild").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void theViewerBannedPeopleAndPeopleWhoHideThemselvesAreNotListed() throws Exception {
        person("zzlisted", "Visible");
        User hidden = person("zzhidden", "Hidden");
        hidden.setListed(false);
        userRepository.saveAndFlush(hidden);
        User banned = person("zzbanned", "Banned");
        bans.saveAndFlush(new Ban(banned, createUser(Role.ADMIN), "test"));

        list(viewer, "q", "zzlisted").andExpect(jsonPath("$.totalElements").value(1));
        list(viewer, "q", "zzhidden").andExpect(jsonPath("$.totalElements").value(0));
        list(viewer, "q", "zzbanned").andExpect(jsonPath("$.totalElements").value(0));
        // The viewer is never in their own list.
        list(viewer, "q", "zzviewer").andExpect(jsonPath("$.totalElements").value(0));
        // Hiding from the list does not hide the person: their profile is still there.
        call(viewer, get("/api/users/" + hidden.getId())).andExpect(status().isOk());
    }

    @Test
    void thePlaceIsShownOnlyForModesThatShareIt() throws Exception {
        place(person("zzshift", "S"), LocationMode.SHIFTED, -45.0, -150.0, zonia, north);
        place(person("zzregion", "R"), LocationMode.REGION_ONLY, -45.0, -150.0, zonia, south);
        place(person("zzanon", "A"), LocationMode.ANONYMOUS, -45.0, -150.0, zonia, north);

        list(viewer, "q", "zz")
                .andExpect(jsonPath("$.content[?(@.username =~ /zzshift.*/)].countryName").value(contains("Zonia")))
                .andExpect(jsonPath("$.content[?(@.username =~ /zzshift.*/)].regionName").value(contains("Zonia North")))
                .andExpect(jsonPath("$.content[?(@.username =~ /zzshift.*/)].latitude").value(contains(-44.99)))
                .andExpect(jsonPath("$.content[?(@.username =~ /zzregion.*/)].countryName").value(contains("Zonia")))
                .andExpect(jsonPath("$.content[?(@.username =~ /zzregion.*/)].latitude").value(contains(nullValue())))
                .andExpect(jsonPath("$.content[?(@.username =~ /zzanon.*/)].countryName").value(contains(nullValue())))
                .andExpect(jsonPath("$.content[?(@.username =~ /zzanon.*/)].latitude").value(contains(nullValue())));
    }

    @Test
    void nearbyListsPeopleWithAPinInsideTheRadiusNearestFirstAndNeedsYourOwnLocation() throws Exception {
        double km = 1 / 111.195;
        place(viewer, LocationMode.SHIFTED, -45.0, -150.0, zonia, north);
        User far = place(person("zzfar", "F"), LocationMode.SHIFTED, -45.0 + 80 * km, -150.0, zonia, north);
        User close = place(person("zznear", "N"), LocationMode.SHIFTED, -45.0 + 12 * km, -150.0, zonia, north);
        place(person("zzout", "O"), LocationMode.SHIFTED, -45.0 + 300 * km, -150.0, zonia, north);
        place(person("zzregiononly", "R"), LocationMode.REGION_ONLY, -45.0 + 5 * km, -150.0, zonia, north);

        list(viewer, "scope", "NEARBY", "radiusKm", "100", "q", "zz")
                .andExpect(jsonPath("$.content[*].id").value(contains(close.getId().intValue(), far.getId().intValue())))
                .andExpect(jsonPath("$.content[0].distanceKm").value(org.hamcrest.Matchers.closeTo(12, 2)));

        User nowhere = person("zznowhere", "W");
        list(nowhere, "scope", "NEARBY").andExpect(status().isBadRequest());
    }

    @Test
    void aZoneListsTheCountryOrOneRegionOfIt() throws Exception {
        User inNorth = place(person("zzin1", "A"), LocationMode.SHIFTED, -45.0, -150.0, zonia, north);
        User inSouth = place(person("zzin2", "B"), LocationMode.REGION_ONLY, -46.0, -150.0, zonia, south);
        place(person("zzelsewhere", "C"), LocationMode.SHIFTED, -47.0, -150.0, countries.save(new Country("QY", "Zovia", "Zovian", null, 0.0, 0.0)), null);
        place(person("zzhiddenzone", "D"), LocationMode.ANONYMOUS, -45.0, -150.0, zonia, north);

        list(viewer, "scope", "ZONE", "countryCode", "qx", "q", "zz")
                .andExpect(jsonPath("$.content[*].id").value(containsInAnyOrder(inNorth.getId().intValue(), inSouth.getId().intValue())));
        list(viewer, "scope", "ZONE", "countryCode", "QX", "regionCode", "QX-S", "q", "zz")
                .andExpect(jsonPath("$.content[*].id").value(contains(inSouth.getId().intValue())));
        list(viewer, "scope", "ZONE").andExpect(status().isBadRequest());
    }

    @Test
    void friendsListsOnlyAcceptedFriends() throws Exception {
        User friend = person("zzfriend", "F");
        User theirs = person("zzfriendtoo", "G");
        User pending = person("zzpending", "P");
        person("zzstranger", "S");
        befriend(viewer, friend, FriendshipStatus.ACCEPTED);
        befriend(theirs, viewer, FriendshipStatus.ACCEPTED);
        befriend(viewer, pending, FriendshipStatus.PENDING);

        list(viewer, "scope", "FRIENDS", "q", "zz")
                .andExpect(jsonPath("$.content[*].id").value(containsInAnyOrder(friend.getId().intValue(), theirs.getId().intValue())))
                .andExpect(jsonPath("$.content[0].relationship").value("FRIENDS"));
    }

    @Test
    void relationshipsAreShownFromTheViewersSide() throws Exception {
        User sent = person("zzsent", "A");
        User received = person("zzreceived", "B");
        befriend(viewer, sent, FriendshipStatus.PENDING);
        befriend(received, viewer, FriendshipStatus.PENDING);
        person("zznone", "C");

        list(viewer, "q", "zz")
                .andExpect(jsonPath("$.content[?(@.username =~ /zzsent.*/)].relationship").value(contains("REQUEST_SENT")))
                .andExpect(jsonPath("$.content[?(@.username =~ /zzreceived.*/)].relationship").value(contains("REQUEST_RECEIVED")))
                .andExpect(jsonPath("$.content[?(@.username =~ /zznone.*/)].relationship").value(contains("NONE")));
    }

    @Test
    void onlinePeopleComeFirstAndCanBeListedOnTheirOwn() throws Exception {
        User offline = person("zzaaoffline", "A");
        User online = person("zzzzonline", "B");
        User secret = person("zzsecret", "C");
        secret.setShowOnline(false);
        userRepository.saveAndFlush(secret);
        presence.touch(online.getId());
        presence.touch(secret.getId());

        // Alphabetically "offline" would come first, but online people are listed first.
        list(viewer, "q", "zz")
                .andExpect(jsonPath("$.content[0].id").value(online.getId().intValue()))
                .andExpect(jsonPath("$.content[0].online").value(true))
                .andExpect(jsonPath("$.content[?(@.username =~ /zzaaoffline.*/)].online").value(contains(false)))
                // Someone who hides their status never shows as online, even when they are.
                .andExpect(jsonPath("$.content[?(@.username =~ /zzsecret.*/)].online").value(contains(false)));
        list(viewer, "scope", "ONLINE", "q", "zz")
                .andExpect(jsonPath("$.content[*].id").value(contains(online.getId().intValue())));
    }

    @Test
    void aProfileShowsOnlineStatusOnlyIfSharedAndTheRelationship() throws Exception {
        User other = person("zzprofile", "P");
        presence.touch(other.getId());
        befriend(viewer, other, FriendshipStatus.ACCEPTED);

        call(viewer, get("/api/users/" + other.getId()))
                .andExpect(jsonPath("$.online").value(true))
                .andExpect(jsonPath("$.relationship").value("FRIENDS"));

        other.setShowOnline(false);
        userRepository.saveAndFlush(other);
        call(viewer, get("/api/users/" + other.getId())).andExpect(jsonPath("$.online").value(false));
    }

    @Test
    void resultsArePaged() throws Exception {
        for (int i = 0; i < 5; i++) {
            person("zzpage" + i, "P");
        }

        list(viewer, "q", "zzpage", "size", "2", "page", "1")
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.page").value(1));
    }

    @Test
    void badRequestsAreRefused() throws Exception {
        list(viewer, "size", "51").andExpect(status().isBadRequest());
        list(viewer, "scope", "EVERYTHING").andExpect(status().isBadRequest());
        list(viewer, "radiusKm", "0").andExpect(status().isBadRequest());
        list(viewer, "countryCode", "ITALY", "scope", "ZONE").andExpect(status().isBadRequest());
        list(viewer, "q", "bad\u0000name").andExpect(status().isBadRequest());
        list(viewer, "q", "x".repeat(51)).andExpect(status().isBadRequest());
    }

    @Test
    void aLoginIsNeeded() throws Exception {
        mvc.perform(get("/api/people")).andExpect(status().isUnauthorized());
    }
}
