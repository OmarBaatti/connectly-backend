package com.connectly.seed;

import com.connectly.chat.*;
import com.connectly.geo.CountryRepository;
import com.connectly.geo.RegionRepository;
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
    RegionRepository regionRepository;
    @Autowired
    RegionChatRoomRepository regionChatRoomRepository;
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
        assertThat(regionRepository.count()).isGreaterThan(3000);
        assertThat(regionChatRoomRepository.count()).isEqualTo(regionRepository.count());
        assertThat(regionRepository.findAllWithCountry())
                .filteredOn(r -> r.getCountry().getCode().equals("IT"))
                .extracting(r -> r.getName())
                .hasSize(20)
                .contains("Lombardy", "Lazio", "Tuscany");
        assertThat(categoryRepository.count()).isGreaterThan(0);
        assertThat(interestChatRoomRepository.count()).isEqualTo(categoryRepository.count());
        assertThat(countryRepository.findByCode("IT")).hasValueSatisfying(
                italy -> assertThat(italy.getDemonym()).isEqualTo("Italian"));
    }

    @Test
    void everySeededSubjectStartsWithAnEmojiIcon() {
        seeder.seed();

        assertThat(categoryRepository.findByName("IT")).hasValueSatisfying(it -> assertThat(it.getEmoji()).isEqualTo("💻"));
        assertThat(categoryRepository.findByName("Readers")).hasValueSatisfying(it -> assertThat(it.getEmoji()).isEqualTo("📚"));
    }

    @Test
    void aSubjectThatAlreadyHasAnImageKeepsItAndGetsNoEmoji() {
        seeder.seed();
        var science = categoryRepository.findByName("Science").orElseThrow();
        science.setEmoji(null);
        science.setImageUrl("http://example.test/science.png");
        categoryRepository.saveAndFlush(science);

        seeder.seed();

        assertThat(science.getEmoji()).isNull();
    }

    @Test
    void seededRegionsCarryTheCodeOfTheirMapPolygon() {
        seeder.seed();

        assertThat(regionRepository.findAllWithCountry())
                .filteredOn(r -> r.getCountry().getCode().equals("IT"))
                .allSatisfy(region -> assertThat(region.getCode()).as(region.getName()).isNotBlank());
        assertThat(regionRepository.findAll().stream().map(r -> r.getCode()).filter(java.util.Objects::nonNull).toList())
                .isNotEmpty().doesNotHaveDuplicates();
    }

    @Test
    void aRegionFromAnEarlierVersionWithoutACodeGetsItsPolygonLinked() {
        seeder.seed();
        var lazio = regionRepository.findAllWithCountry().stream()
                .filter(r -> r.getCountry().getCode().equals("IT") && r.getName().equals("Lazio")).findFirst().orElseThrow();
        String code = lazio.getCode();
        lazio.setCode(null);
        regionRepository.saveAndFlush(lazio);

        seeder.seed();

        assertThat(lazio.getCode()).isEqualTo(code);
    }

    @Test
    void seedingTwiceDoesNotDuplicateAnything() {
        seeder.seed();
        long countries = countryRepository.count();
        long rooms = countryChatRoomRepository.count();
        long regions = regionRepository.count();

        seeder.seed();

        assertThat(countryRepository.count()).isEqualTo(countries);
        assertThat(countryChatRoomRepository.count()).isEqualTo(rooms);
        assertThat(regionRepository.count()).isEqualTo(regions);
        assertThat(globalChatRoomRepository.count()).isEqualTo(1);
    }
}
