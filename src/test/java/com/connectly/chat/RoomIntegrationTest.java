package com.connectly.chat;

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
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoomIntegrationTest extends IntegrationTestBase {

    @Autowired
    CountryRepository countryRepository;
    @Autowired
    RegionRepository regionRepository;
    @Autowired
    ChatRoomRepository roomRepository;
    @Autowired
    CategoryRepository categoryRepository;
    @Autowired
    RoomMessageRepository messageRepository;

    User viewer;
    ChatRoom global, countryRoom, northRoom, southRoom, globalInterest, countryInterest;

    @BeforeEach
    void setUp() {
        viewer = createUser(Role.USER);
        Country country = countryRepository.save(new Country("ZZ", "ZZTest Land", "Testlander", "http://flag/zz.png", 0.0, 0.0));
        Region north = regionRepository.save(new Region("ZZTest North", country));
        Region south = regionRepository.save(new Region("ZZTest South", country));
        Category books = categoryRepository.save(new Category("ZZTest Books", "books"));

        global = roomRepository.save(new GlobalChatRoom("ZZTest Global"));
        countryRoom = roomRepository.save(new CountryChatRoom(country));
        northRoom = roomRepository.save(new RegionChatRoom(north));
        southRoom = roomRepository.save(new RegionChatRoom(south));
        globalInterest = roomRepository.save(new InterestChatRoom(books, null));
        countryInterest = roomRepository.save(new InterestChatRoom(books, country));
    }

    @Test
    void listsRoomsOfEveryKindSortedByName() throws Exception {
        search("q=ZZTest")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.content[*].name").value(contains(
                        "ZZTest Books", "ZZTest Books - ZZTest Land", "ZZTest Global",
                        "ZZTest Land", "ZZTest North", "ZZTest South")));
    }

    @Test
    void filtersByTypeCountryAndTextTogether() throws Exception {
        search("q=ZZTest&type=REGION").andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].type").value(everyItem(is("REGION"))));
        search("q=ZZTest&type=COUNTRY").andExpect(jsonPath("$.totalElements").value(1));
        search("q=ZZTest&type=GLOBAL").andExpect(jsonPath("$.totalElements").value(1));
        search("q=ZZTest&type=INTEREST").andExpect(jsonPath("$.totalElements").value(2));

        // Lower-case country code works; global rooms and the global interest room have no country.
        search("countryCode=zz").andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[*].id").value(containsInAnyOrder(
                        countryRoom.getId().intValue(), northRoom.getId().intValue(),
                        southRoom.getId().intValue(), countryInterest.getId().intValue())));
        search("countryCode=ZZ&type=REGION&q=north").andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(northRoom.getId().intValue()));
    }

    @Test
    void eachKindOfRoomReportsItsContext() throws Exception {
        search("q=ZZTest North").andExpect(jsonPath("$.content[0].type").value("REGION"))
                .andExpect(jsonPath("$.content[0].regionName").value("ZZTest North"))
                .andExpect(jsonPath("$.content[0].countryCode").value("ZZ"))
                .andExpect(jsonPath("$.content[0].countryName").value("ZZTest Land"))
                .andExpect(jsonPath("$.content[0].flagUrl").value("http://flag/zz.png"));
        search("q=ZZTest Global").andExpect(jsonPath("$.content[0].type").value("GLOBAL"))
                .andExpect(jsonPath("$.content[0].countryCode").value(nullValue()))
                .andExpect(jsonPath("$.content[0].regionName").value(nullValue()));
        search("q=ZZTest Books&countryCode=ZZ").andExpect(jsonPath("$.content[0].categoryName").value("ZZTest Books"))
                .andExpect(jsonPath("$.content[0].countryCode").value("ZZ"));
    }

    @Test
    void activityCountsIgnoreDeletedMessagesAndDriveTheActivitySort() throws Exception {
        Instant now = Instant.now();
        message(southRoom, now.minusSeconds(300), false);
        message(southRoom, now.minusSeconds(200), false);
        message(countryRoom, now.minusSeconds(100), false);
        message(countryRoom, now.minusSeconds(10), true);   // deleted: must not count or become "last"

        search("q=ZZTest&sort=ACTIVITY")
                .andExpect(jsonPath("$.content[0].id").value(countryRoom.getId().intValue()))
                .andExpect(jsonPath("$.content[0].messageCount").value(1))
                .andExpect(jsonPath("$.content[1].id").value(southRoom.getId().intValue()))
                .andExpect(jsonPath("$.content[1].messageCount").value(2))
                .andExpect(jsonPath("$.content[1].lastMessageAt").isNotEmpty())
                // Rooms nobody wrote in come last, alphabetically.
                .andExpect(jsonPath("$.content[2].name").value("ZZTest Books"))
                .andExpect(jsonPath("$.content[2].messageCount").value(0))
                .andExpect(jsonPath("$.content[2].lastMessageAt").value(nullValue()));
    }

    @Test
    void resultsArePaginated() throws Exception {
        search("q=ZZTest&size=4&page=1")
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void searchTextIsLiteralNotAPattern() throws Exception {
        search("q=%").andExpect(jsonPath("$.totalElements").value(0));
        search("q=ZZTest_Global").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void badParametersAreRejected() throws Exception {
        search("size=0").andExpect(status().isBadRequest());
        search("size=101").andExpect(status().isBadRequest());
        search("page=-1").andExpect(status().isBadRequest());
        search("type=NOPE").andExpect(status().isBadRequest());
        search("sort=NOPE").andExpect(status().isBadRequest());
        search("countryCode=ABC").andExpect(status().isBadRequest());
        search("q=" + "x".repeat(51)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/rooms")).andExpect(status().isUnauthorized());
    }

    @Test
    void aSingleRoomCanBeFetchedById() throws Exception {
        mvc.perform(get("/api/rooms/" + southRoom.getId()).header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ZZTest South"))
                .andExpect(jsonPath("$.type").value("REGION"));
        mvc.perform(get("/api/rooms/999999999").header(HttpHeaders.AUTHORIZATION, bearer(viewer)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/rooms/" + southRoom.getId())).andExpect(status().isUnauthorized());
    }

    private ResultActions search(String query) throws Exception {
        return mvc.perform(get("/api/rooms?" + query).header(HttpHeaders.AUTHORIZATION, bearer(viewer)));
    }

    private void message(ChatRoom room, Instant at, boolean deleted) {
        RoomMessage message = new RoomMessage(viewer, "hello", room);
        message.setCreatedAt(at);
        message.setDeleted(deleted);
        messageRepository.saveAndFlush(message);
    }
}
