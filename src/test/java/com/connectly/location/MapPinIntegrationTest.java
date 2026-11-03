package com.connectly.location;

import com.connectly.moderation.Ban;
import com.connectly.moderation.BanRepository;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.LocationMode;
import com.connectly.user.Role;
import com.connectly.user.User;
import com.connectly.user.UserLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pins are checked in a remote corner of the Pacific (around 45°S 150°W) so data already in the database
 * cannot show up in these areas.
 */
class MapPinIntegrationTest extends IntegrationTestBase {

    @Autowired
    BanRepository bans;

    User viewer;
    User near1;
    User near2;
    User far;

    @BeforeEach
    void setUp() {
        viewer = place(createUser(Role.USER), LocationMode.SHIFTED, -45.0, -150.0);
        near1 = place(createUser(Role.USER), LocationMode.SHIFTED, -45.50, -150.50);
        near2 = place(createUser(Role.USER), LocationMode.SHIFTED, -45.51, -150.51);   // about 1.5 km from near1
        far = place(createUser(Role.USER), LocationMode.SHIFTED, -40.0, -140.0);
    }

    /** Puts a user at a shifted point; the real position is somewhere else entirely, to show it is never used. */
    private User place(User user, LocationMode mode, double lat, double lng) {
        UserLocation location = userLocationRepository.findByUserId(user.getId()).orElseThrow();
        location.setMode(mode);
        location.setPublicLatitude(lat);
        location.setPublicLongitude(lng);
        location.setRealLatitude(10.123456);
        location.setRealLongitude(20.654321);
        userLocationRepository.saveAndFlush(location);
        return user;
    }

    private ResultActions pins(User as, double west, double south, double east, double north, double zoom) throws Exception {
        return call(as, get("/api/map/pins")
                .param("west", String.valueOf(west)).param("south", String.valueOf(south))
                .param("east", String.valueOf(east)).param("north", String.valueOf(north))
                .param("zoom", String.valueOf(zoom)));
    }

    @Test
    void theWholeMapCanBeFetchedUngroupedForClientSideGrouping() throws Exception {
        call(viewer, get("/api/map/people"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + near1.getId() + ")].latitude").value(org.hamcrest.Matchers.contains(-45.50)))
                .andExpect(jsonPath("$[?(@.id==" + near2.getId() + ")].username").isNotEmpty())
                .andExpect(jsonPath("$[?(@.id==" + far.getId() + ")]").isNotEmpty())
                // the viewer draws their own pin, and no real position is ever sent
                .andExpect(jsonPath("$[?(@.id==" + viewer.getId() + ")]").isEmpty())
                .andExpect(content().string(not(containsString("10.123456"))))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", containsString("max-age=10")));
    }

    @Test
    void peopleWhoHideOrAreBannedAreNotInTheWholeMap() throws Exception {
        place(near1, LocationMode.REGION_ONLY, -45.50, -150.50);
        bans.saveAndFlush(new Ban(near2, viewer, "test"));

        call(viewer, get("/api/map/people"))
                .andExpect(jsonPath("$[?(@.id==" + near1.getId() + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.id==" + near2.getId() + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.id==" + far.getId() + ")]").isNotEmpty());
    }

    @Test
    void closePeopleMergeIntoOneCountedPinWhenZoomedOut() throws Exception {
        pins(viewer, -155, -50, -145, -42, 5)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].count").value(2))
                .andExpect(jsonPath("$[0].user").doesNotExist());
    }

    @Test
    void theyAppearAsIndividualsWhenZoomedIn() throws Exception {
        pins(viewer, -155, -50, -145, -42, 14)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].count").value(1))
                .andExpect(jsonPath("$[0].user.username").isNotEmpty())
                .andExpect(jsonPath("$[0].user.id").isNumber());
    }

    @Test
    void onlyTheVisibleAreaIsReturned() throws Exception {
        pins(viewer, -145, -45, -135, -35, 14)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].user.id").value(far.getId().intValue()));
        pins(viewer, 100, -10, 110, 0, 14).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void theViewerIsNotInTheirOwnPins() throws Exception {
        // A tight box around the viewer: nobody else is there, and the viewer does not count as someone else.
        
        pins(viewer, -150.1, -45.1, -149.9, -44.9, 14).andExpect(jsonPath("$", hasSize(0)));
        // near1 sees near2 (and the viewer is not in the way)
        pins(near1, -150.6, -45.6, -150.4, -45.4, 14)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].user.id").value(near2.getId().intValue()));
    }

    @Test
    void onlyPeopleWhoChoseToShowAPointAppearAndBannedPeopleDoNot() throws Exception {
        place(createUser(Role.USER), LocationMode.REGION_ONLY, -45.2, -150.2);
        place(createUser(Role.USER), LocationMode.ANONYMOUS, -45.3, -150.3);
        User banned = place(createUser(Role.USER), LocationMode.SHIFTED, -45.4, -150.4);
        bans.saveAndFlush(new Ban(banned, createUser(Role.ADMIN), "test"));

        // the box holds the region-only, the anonymous and the banned user, and none of them is on the map
        pins(viewer, -150.45, -45.45, -150.15, -45.15, 14).andExpect(jsonPath("$", hasSize(0)));
        // the wide box still holds the two ordinary users
        pins(viewer, -155, -50, -145, -42, 14).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void anAreaCrossingTheDateLineFindsPeopleOnBothSides() throws Exception {
        User east = place(createUser(Role.USER), LocationMode.SHIFTED, -45.0, 179.9);
        User west = place(createUser(Role.USER), LocationMode.SHIFTED, -45.0, -179.9);

        pins(viewer, 179, -46, -179, -44, 14)
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].user.id").value(org.hamcrest.Matchers.containsInAnyOrder(
                        east.getId().intValue(), west.getId().intValue())));
    }

    @Test
    void realPositionsNeverLeave() throws Exception {
        pins(viewer, -155, -50, -145, -42, 14)
                .andExpect(content().string(not(containsString("10.123456"))))
                .andExpect(content().string(not(containsString("20.654321"))));
    }

    @Test
    void badAreasAreRefused() throws Exception {
        pins(viewer, -155, -42, -145, -50, 5).andExpect(status().isBadRequest());       // south above north
        pins(viewer, -155, -50, -145, -42, 40).andExpect(status().isBadRequest());      // zoom out of range
        pins(viewer, -200, -50, -145, -42, 5).andExpect(status().isBadRequest());       // longitude out of range
        call(viewer, get("/api/map/pins").param("west", "1")).andExpect(status().isBadRequest());
    }

    @Test
    void aLoginIsNeeded() throws Exception {
        mvc.perform(get("/api/map/pins").param("west", "-1").param("south", "-1").param("east", "1").param("north", "1").param("zoom", "3"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theGridGetsFinerWithEveryZoomStep() {
        assertEquals(MapService.cellDegrees(3) / 2, MapService.cellDegrees(4), 1e-9);
        assertEquals(0.0001, MapService.cellDegrees(22), 1e-12);   // never finer than about one building
    }
}
