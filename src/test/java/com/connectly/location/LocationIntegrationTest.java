package com.connectly.location;

import com.connectly.common.BadRequestException;
import com.connectly.common.ServiceUnavailableException;
import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import com.connectly.geo.Region;
import com.connectly.geo.RegionRepository;
import com.connectly.chat.RegionChatRoomRepository;
import com.connectly.moderation.Ban;
import com.connectly.moderation.BanRepository;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.LocationMode;
import com.connectly.user.Role;
import com.connectly.user.User;
import com.connectly.user.UserLocation;
import com.connectly.user.UserLocationRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LocationIntegrationTest extends IntegrationTestBase {

    private static final GeoPoint ROME = new GeoPoint(41.9028, 12.4964);
    private static final GeoPoint MILAN = new GeoPoint(45.4642, 9.1900);

    @MockitoBean
    ReverseGeocoder geocoder;

    @Autowired
    CountryRepository countryRepository;
    @Autowired
    RegionRepository regionRepository;
    @Autowired
    RegionChatRoomRepository regionChatRoomRepository;
    @Autowired
    UserLocationRepository locationRepository;
    @Autowired
    BanRepository banRepository;

    Country testland;

    @BeforeEach
    void setUp() {
        testland = countryRepository.save(new Country("ZZ", "Testland", "Testlander", null, 0.0, 0.0));
        when(geocoder.reverse(any(GeoPoint.class))).thenReturn(new ResolvedPlace("ZZ", "Test Region"));
    }

    @Test
    void shiftedPointIsFiveToTenKilometresAwayStoredAndNeverTheRealOne() throws Exception {
        User user = createUser(Role.USER);

        String body = put(user, "SHIFTED", ROME).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("SHIFTED"))
                .andExpect(jsonPath("$.countryCode").value("ZZ"))
                .andExpect(jsonPath("$.regionName").value("Test Region"))
                .andExpect(content().string(not(containsString("41.9028"))))
                .andExpect(content().string(not(containsString("12.4964"))))
                .andReturn().getResponse().getContentAsString();
        GeoPoint shown = point(body);
        assertThat(GeoMath.distanceKm(ROME, shown)).isBetween(4.99, 10.01);

        // Reading it again, many times, always gives the stored value.
        for (int i = 0; i < 5; i++) {
            assertThat(point(get(user).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()))
                    .isEqualTo(shown);
        }
        // Switching modes back and forth does not make a new sample either.
        put(user, "ANONYMOUS", null).andExpect(status().isOk());
        put(user, "REGION_ONLY", null).andExpect(status().isOk());
        assertThat(point(put(user, "SHIFTED", null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()))
                .isEqualTo(shown);

        UserLocation stored = locationRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(stored.getRealLatitude()).isEqualTo(ROME.latitude());
        assertThat(stored.getPublicLatitude()).isEqualTo(shown.latitude());
    }

    @Test
    void otherUsersOnlySeeWhatTheOwnersModeAllows() throws Exception {
        User owner = createUser(Role.USER);
        User viewer = createUser(Role.USER);
        put(owner, "SHIFTED", ROME).andExpect(status().isOk());

        profile(owner, viewer)
                .andExpect(jsonPath("$.location.mode").value("SHIFTED"))
                .andExpect(jsonPath("$.location.countryName").value("Testland"))
                .andExpect(jsonPath("$.location.regionName").value("Test Region"))
                .andExpect(jsonPath("$.location.latitude").isNumber())
                .andExpect(content().string(not(containsString("41.9028"))));

        put(owner, "REGION_ONLY", null).andExpect(status().isOk());
        profile(owner, viewer)
                .andExpect(jsonPath("$.location.regionName").value("Test Region"))
                .andExpect(jsonPath("$.location.latitude").value(nullValue()))
                .andExpect(jsonPath("$.location.longitude").value(nullValue()));

        put(owner, "ANONYMOUS", null).andExpect(status().isOk());
        profile(owner, viewer).andExpect(jsonPath("$.location").doesNotExist());
    }

    @Test
    void positionCanOnlyChangeOnceADay() throws Exception {
        User user = createUser(Role.USER);
        put(user, "SHIFTED", ROME).andExpect(status().isOk());

        // Same place (under 1 km away) is not a change.
        put(user, "SHIFTED", new GeoPoint(ROME.latitude() + 0.002, ROME.longitude())).andExpect(status().isOk());
        // A real move is refused during the cooldown.
        put(user, "SHIFTED", MILAN).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
        assertThat(locationRepository.findByUserId(user.getId()).orElseThrow().getRealLatitude()).isEqualTo(ROME.latitude());
    }

    @Test
    void movingFarGeneratesANewShiftedPointButMovingALittleKeepsTheOldOne() throws Exception {
        User user = createUser(Role.USER);
        GeoPoint inRome = point(put(user, "SHIFTED", ROME).andReturn().getResponse().getContentAsString());

        expireCooldown(user);
        GeoPoint inMilan = point(put(user, "SHIFTED", MILAN).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(inMilan).isNotEqualTo(inRome);
        assertThat(GeoMath.distanceKm(MILAN, inMilan)).isBetween(4.99, 10.01);

        // About 3 km north of Milan: same shifted point, but the region is refreshed.
        expireCooldown(user);
        when(geocoder.reverse(any(GeoPoint.class))).thenReturn(new ResolvedPlace("ZZ", "Another Region"));
        String body = put(user, "SHIFTED", new GeoPoint(MILAN.latitude() + 0.027, MILAN.longitude()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regionName").value("Another Region"))
                .andReturn().getResponse().getContentAsString();
        assertThat(point(body)).isEqualTo(inMilan);
        assertThat(locationRepository.findByUserId(user.getId()).orElseThrow().getRealLatitude()).isEqualTo(MILAN.latitude());
    }

    @Test
    void unknownRegionsAreCreatedWithTheirChatRoomAndKnownOnesAreReusedDespiteSpelling() throws Exception {
        Region existing = regionRepository.save(new Region("Île-de-Test", testland));
        long regionsBefore = regionRepository.count();
        User first = createUser(Role.USER);
        User second = createUser(Role.USER);

        when(geocoder.reverse(any(GeoPoint.class))).thenReturn(new ResolvedPlace("ZZ", "Ile de Test"));
        put(first, "REGION_ONLY", ROME).andExpect(status().isOk()).andExpect(jsonPath("$.regionName").value("Île-de-Test"));
        assertThat(regionRepository.count()).isEqualTo(regionsBefore);
        assertThat(locationRepository.findByUserId(first.getId()).orElseThrow().getRegion().getId()).isEqualTo(existing.getId());

        when(geocoder.reverse(any(GeoPoint.class))).thenReturn(new ResolvedPlace("ZZ", "Brand New Region"));
        put(second, "REGION_ONLY", MILAN).andExpect(status().isOk());
        Region created = regionRepository.findByCountry(testland).stream()
                .filter(region -> region.getName().equals("Brand New Region")).findFirst().orElseThrow();
        assertThat(regionChatRoomRepository.findAllRegionIds()).contains(created.getId());
        assertThat(regionRepository.count()).isEqualTo(regionsBefore + 1);
    }

    @Test
    void invalidRequestsAreRejectedBeforeAnythingChanges() throws Exception {
        User user = createUser(Role.USER);

        rawPut(user, "{\"mode\":\"SHIFTED\",\"latitude\":41.9}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("latitude and longitude must be sent together"));
        rawPut(user, "{\"mode\":\"SHIFTED\",\"latitude\":120,\"longitude\":12}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[*].field").value(hasItem("latitude")));
        rawPut(user, "{\"mode\":\"NOWHERE\"}").andExpect(status().isBadRequest());
        rawPut(user, "{}").andExpect(status().isBadRequest());
        put(user, "SHIFTED", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This mode needs a position: send latitude and longitude"));
        put(user, "REGION_ONLY", null).andExpect(status().isBadRequest());
        put(user, "ANONYMOUS", null).andExpect(status().isOk());
    }

    @Test
    void geocodingProblemsLeaveTheLocationUntouched() throws Exception {
        User user = createUser(Role.USER);

        when(geocoder.reverse(any(GeoPoint.class))).thenThrow(new ServiceUnavailableException("The geocoding service is not available right now"));
        put(user, "SHIFTED", ROME).andExpect(status().isServiceUnavailable());
        when(geocoder.reverse(any(GeoPoint.class))).thenThrow(new BadRequestException("That position is not inside any country"));
        put(user, "SHIFTED", new GeoPoint(0, -30)).andExpect(status().isBadRequest());
        when(geocoder.reverse(any(GeoPoint.class))).thenReturn(new ResolvedPlace("QQ", "Nowhere"));
        put(user, "SHIFTED", ROME).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("That country is not supported"));

        get(user).andExpect(jsonPath("$.mode").value("ANONYMOUS")).andExpect(jsonPath("$.latitude").value(nullValue()));
    }

    @Test
    void deletingTheLocationForgetsEverything() throws Exception {
        User user = createUser(Role.USER);
        put(user, "SHIFTED", ROME).andExpect(status().isOk());

        mvc.perform(delete("/api/users/me/location").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isNoContent());

        UserLocation stored = locationRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(stored.getMode()).isEqualTo(LocationMode.ANONYMOUS);
        assertThat(stored.getRealLatitude()).isNull();
        assertThat(stored.getPublicLatitude()).isNull();
        assertThat(stored.getCountry()).isNull();
        // And a new position can be set right away.
        put(user, "SHIFTED", MILAN).andExpect(status().isOk());
    }

    @Test
    void nearbyListsOnlyVisibleUsersInsideTheRadiusNearestFirst() throws Exception {
        // A remote corner of the Pacific, so people already in the database cannot be "near". The points lie on one
        // meridian, where a degree of latitude is 111.2 km, which gives the distances below.
        double km = 1 / 111.195;
        GeoPoint home = new GeoPoint(-45.0, -150.0);
        User me = createUser(Role.USER);
        place(me, LocationMode.SHIFTED, home);
        User tivoli = createUser(Role.USER);
        place(tivoli, LocationMode.SHIFTED, new GeoPoint(-45.0 + 26 * km, -150.0));    // 26 km
        User naples = createUser(Role.USER);
        place(naples, LocationMode.SHIFTED, new GeoPoint(-45.0 + 190 * km, -150.0));   // 190 km
        User milan = createUser(Role.USER);
        place(milan, LocationMode.SHIFTED, new GeoPoint(-45.0 + 480 * km, -150.0));    // 480 km
        User regionOnly = createUser(Role.USER);
        place(regionOnly, LocationMode.REGION_ONLY, new GeoPoint(-44.99, -150.0));
        User anonymous = createUser(Role.USER);
        place(anonymous, LocationMode.ANONYMOUS, new GeoPoint(-44.99, -150.0));
        User banned = createUser(Role.USER);
        place(banned, LocationMode.SHIFTED, new GeoPoint(-44.99, -150.0));
        banRepository.saveAndFlush(new Ban(banned, createUser(Role.MODERATOR), "test"));

        nearby(me, "radiusKm=50")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[*].username").value(contains(tivoli.getUsername())))
                .andExpect(jsonPath("$.content[0].distanceKm").value(org.hamcrest.Matchers.closeTo(26, 3)));
        nearby(me, "radiusKm=250")
                .andExpect(jsonPath("$.content[*].username").value(contains(tivoli.getUsername(), naples.getUsername())));
        nearby(me, "radiusKm=500")
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[2].username").value(milan.getUsername()))
                .andExpect(content().string(not(containsString(regionOnly.getUsername()))))
                .andExpect(content().string(not(containsString(anonymous.getUsername()))))
                .andExpect(content().string(not(containsString(banned.getUsername()))))
                .andExpect(content().string(not(containsString(me.getUsername()))));

        nearby(me, "radiusKm=500&size=1&page=1")
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].username").value(naples.getUsername()))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void nearbyNeedsAPositionAndSaneParameters() throws Exception {
        User withoutPosition = createUser(Role.USER);

        nearby(withoutPosition, "radiusKm=50").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Set your location before searching for people nearby"));
        User me = createUser(Role.USER);
        place(me, LocationMode.ANONYMOUS, ROME);
        nearby(me, "radiusKm=1000").andExpect(status().isBadRequest());
        nearby(me, "size=500").andExpect(status().isBadRequest());
        nearby(me, "page=-1").andExpect(status().isBadRequest());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/users/nearby"))
                .andExpect(status().isUnauthorized());
    }

    // --- helpers -------------------------------------------------------------------------

    private ResultActions put(User user, String mode, GeoPoint point) throws Exception {
        String json = point == null
                ? "{\"mode\":\"" + mode + "\"}"
                : "{\"mode\":\"" + mode + "\",\"latitude\":" + point.latitude() + ",\"longitude\":" + point.longitude() + "}";
        return rawPut(user, json);
    }

    private ResultActions rawPut(User user, String json) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/users/me/location")
                .header(HttpHeaders.AUTHORIZATION, bearer(user)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions get(User user) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/users/me/location")
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions profile(User owner, User viewer) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/users/" + owner.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(viewer))).andExpect(status().isOk());
    }

    private ResultActions nearby(User user, String query) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/users/nearby?" + query)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private GeoPoint point(String json) {
        return new GeoPoint(((Number) JsonPath.read(json, "$.latitude")).doubleValue(),
                ((Number) JsonPath.read(json, "$.longitude")).doubleValue());
    }

    /** Writes a location straight to the database; the public point equals the real one here. */
    private void place(User user, LocationMode mode, GeoPoint point) {
        UserLocation location = locationRepository.findByUserId(user.getId()).orElseThrow();
        location.setMode(mode);
        location.setRealLatitude(point.latitude());
        location.setRealLongitude(point.longitude());
        location.setPublicLatitude(point.latitude());
        location.setPublicLongitude(point.longitude());
        location.setCountry(testland);
        locationRepository.saveAndFlush(location);
    }

    private void expireCooldown(User user) {
        UserLocation location = locationRepository.findByUserId(user.getId()).orElseThrow();
        location.setPositionUpdatedAt(Instant.now().minus(Duration.ofHours(25)));
        locationRepository.saveAndFlush(location);
    }
}
