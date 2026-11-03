package com.connectly.zone;

import com.connectly.chat.ChatRoomRepository;
import com.connectly.chat.CountryChatRoom;
import com.connectly.chat.GlobalChatRoom;
import com.connectly.chat.GlobalChatRoomRepository;
import com.connectly.chat.RegionChatRoom;
import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import com.connectly.geo.Region;
import com.connectly.geo.RegionRepository;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The map asks which chat room a country or region opens; only regions with a polygon are offered. */
class ZoneIntegrationTest extends IntegrationTestBase {

    @Autowired
    CountryRepository countryRepository;
    @Autowired
    RegionRepository regionRepository;
    @Autowired
    ChatRoomRepository roomRepository;
    @Autowired
    GlobalChatRoomRepository globalRoomRepository;

    User user;
    CountryChatRoom countryRoom;
    RegionChatRoom northRoom;
    RegionChatRoom southRoom;

    @BeforeEach
    void setUp() {
        user = createUser(Role.USER);
        if (globalRoomRepository.count() == 0) {
            roomRepository.save(new GlobalChatRoom("Global"));
        }
        Country country = countryRepository.save(new Country("ZQ", "Zoneland", "Zonish", null, 0.0, 0.0));
        countryRoom = roomRepository.save(new CountryChatRoom(country));
        southRoom = roomRepository.save(new RegionChatRoom(regionRepository.save(new Region("Zone South", country, "ZQ-2"))));
        northRoom = roomRepository.save(new RegionChatRoom(regionRepository.save(new Region("Zone North", country, "ZQ-1"))));
        roomRepository.save(new RegionChatRoom(regionRepository.save(new Region("Zone Hidden", country))));   // no polygon
    }

    @Test
    void zonesGiveTheGlobalRoomAndEveryCountryWithItsRoom() throws Exception {
        call(user, get("/api/zones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.globalRoomId").isNumber())
                .andExpect(jsonPath("$.countries[?(@.code=='ZQ')].name").value(contains("Zoneland")))
                .andExpect(jsonPath("$.countries[?(@.code=='ZQ')].roomId").value(contains(countryRoom.getId().intValue())));
    }

    @Test
    void aCountryReportsHowManyOfItsRegionsHaveAPolygon() throws Exception {
        call(user, get("/api/zones"))
                .andExpect(jsonPath("$.countries[?(@.code=='ZQ')].mappedRegions").value(contains(2)));
    }

    @Test
    void regionsOfACountryAreOnlyThoseWithAPolygonAndComeSortedWithTheirRooms() throws Exception {
        call(user, get("/api/zones/countries/ZQ/regions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name").value("Zone North"))
                .andExpect(jsonPath("$[0].code").value("ZQ-1"))
                .andExpect(jsonPath("$[0].roomId").value(northRoom.getId().intValue()))
                .andExpect(jsonPath("$[1].name").value("Zone South"))
                .andExpect(jsonPath("$[1].roomId").value(southRoom.getId().intValue()))
                .andExpect(content().string(not(containsString("Zone Hidden"))));
    }

    @Test
    void theCountryCodeIsCaseInsensitiveAndAnUnknownOneIsNotFound() throws Exception {
        call(user, get("/api/zones/countries/zq/regions")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        call(user, get("/api/zones/countries/QQ/regions"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Country not found"));
    }

    @Test
    void aCountryWithoutPolygonsHasAnEmptyList() throws Exception {
        Country plain = countryRepository.save(new Country("ZP", "Plainland", "Plain", null, 0.0, 0.0));
        roomRepository.save(new CountryChatRoom(plain));

        call(user, get("/api/zones/countries/ZP/regions")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void zonesNeedALogin() throws Exception {
        mvc.perform(get("/api/zones")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/zones/countries/ZQ/regions")).andExpect(status().isUnauthorized());
    }
}
