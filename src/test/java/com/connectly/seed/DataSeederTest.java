package com.connectly.seed;

import com.connectly.chat.*;
import com.connectly.geo.CountryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "app.seed.enabled=false")
@Transactional
class DataSeederTest {

    @Autowired
    DataSeeder seeder;
    @Autowired
    CountryRepository countryRepository;
    @Autowired
    CountryChatRoomRepository countryChatRoomRepository;
    @Autowired
    GlobalChatRoomRepository globalChatRoomRepository;
    @Autowired
    CategoryRepository categoryRepository;
    @Autowired
    InterestChatRoomRepository interestChatRoomRepository;

    @Test
    void seedCreatesGlobalRoomCountriesAndCategoriesWithTheirRooms() {
        seeder.seed();

        assertThat(globalChatRoomRepository.count()).isEqualTo(1);
        assertThat(countryRepository.count()).isGreaterThan(200);
        assertThat(countryChatRoomRepository.count()).isEqualTo(countryRepository.count());
        assertThat(categoryRepository.count()).isGreaterThan(0);
        assertThat(interestChatRoomRepository.count()).isEqualTo(categoryRepository.count());
        assertThat(countryRepository.findByCode("IT")).hasValueSatisfying(
                italy -> assertThat(italy.getDemonym()).isEqualTo("Italian"));
    }

    @Test
    void seedingTwiceDoesNotDuplicateAnything() {
        seeder.seed();
        long countries = countryRepository.count();
        long rooms = countryChatRoomRepository.count();

        seeder.seed();

        assertThat(countryRepository.count()).isEqualTo(countries);
        assertThat(countryChatRoomRepository.count()).isEqualTo(rooms);
        assertThat(globalChatRoomRepository.count()).isEqualTo(1);
    }
}
