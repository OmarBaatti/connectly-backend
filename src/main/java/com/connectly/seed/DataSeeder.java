package com.connectly.seed;

import com.connectly.chat.*;
import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Makes sure the fixed part of the data exists at startup: the global room, every country with
 * its chat room, and the interest categories with theirs. Safe to run many times.
 * Regions are not seeded: they are created with their chat room the first time a user's
 * position resolves to them.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataSeeder implements ApplicationRunner {

    private static final Map<String, String> CATEGORIES = Map.ofEntries(
            Map.entry("Readers", "Books, authors and reading habits"),
            Map.entry("IT", "Programming, hardware and tech news"),
            Map.entry("Fitness", "Training, nutrition and health"),
            Map.entry("Gaming", "Video games and board games"),
            Map.entry("Music", "Listening, playing and producing"),
            Map.entry("Travel", "Trips, tips and meetups"),
            Map.entry("Cooking", "Recipes and food culture"),
            Map.entry("Movies & TV", "Films and series"),
            Map.entry("Science", "Discoveries and curiosities"),
            Map.entry("Art & Design", "Drawing, design and creativity"),
            Map.entry("Sports", "Teams, matches and athletes"),
            Map.entry("Photography", "Gear, techniques and shots"));

    private final CountryDataProvider countryDataProvider;
    private final CountryRepository countryRepository;
    private final CountryChatRoomRepository countryChatRoomRepository;
    private final GlobalChatRoomRepository globalChatRoomRepository;
    private final CategoryRepository categoryRepository;
    private final InterestChatRoomRepository interestChatRoomRepository;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.seed.enabled:true}")
    private boolean enabled;

    @Override
    public void run(ApplicationArguments args) {
        if (enabled) {
            seed();
        }
    }

    public void seed() {
        // Only call the external API when something is missing.
        List<CountryData> countries = countryRepository.count() == 0 ? countryDataProvider.load() : List.of();
        transactionTemplate.executeWithoutResult(status -> {
            seedGlobalRoom();
            seedCountries(countries);
            seedCategories();
        });
    }

    private void seedGlobalRoom() {
        if (globalChatRoomRepository.count() == 0) {
            globalChatRoomRepository.save(new GlobalChatRoom("Global"));
            log.info("Created the global chat room");
        }
    }

    private void seedCountries(List<CountryData> data) {
        Set<String> existing = countryRepository.findAll().stream()
                .map(Country::getCode)
                .collect(Collectors.toSet());
        List<Country> created = data.stream()
                .filter(c -> !existing.contains(c.code()))
                .map(c -> new Country(c.code(), c.name(), c.demonym(), c.flagUrl(), c.latitude(), c.longitude()))
                .toList();
        countryRepository.saveAll(created);
        if (!created.isEmpty()) {
            log.info("Created {} countries", created.size());
        }

        // Every country must have exactly one chat room, also if an earlier run stopped halfway.
        List<CountryChatRoom> rooms = countryRepository.findAll().stream()
                .filter(country -> !countryChatRoomRepository.existsByCountry(country))
                .map(CountryChatRoom::new)
                .toList();
        countryChatRoomRepository.saveAll(rooms);
        if (!rooms.isEmpty()) {
            log.info("Created {} country chat rooms", rooms.size());
        }
    }

    private void seedCategories() {
        CATEGORIES.forEach((name, description) -> {
            Category category = categoryRepository.findByName(name)
                    .orElseGet(() -> categoryRepository.save(new Category(name, description)));
            if (!interestChatRoomRepository.existsByCategoryAndCountryIsNull(category)) {
                interestChatRoomRepository.save(new InterestChatRoom(category, null));
                log.info("Created interest chat room for {}", name);
            }
        });
    }
}
