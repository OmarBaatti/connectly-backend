package com.connectly.seed;

import com.connectly.chat.*;
import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import com.connectly.geo.Region;
import com.connectly.geo.RegionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Makes sure the fixed part of the data exists at startup: the global room, every country and
 * every region with its chat room, and the interest categories with theirs. Safe to run many
 * times: it only adds what is missing.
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

    /** The icon each seeded subject starts with; an admin can replace it with an uploaded image. */
    private static final Map<String, String> DEFAULT_EMOJI = Map.ofEntries(
            Map.entry("Readers", "\uD83D\uDCDA"),
            Map.entry("IT", "\uD83D\uDCBB"),
            Map.entry("Fitness", "\uD83D\uDCAA"),
            Map.entry("Gaming", "\uD83C\uDFAE"),
            Map.entry("Music", "\uD83C\uDFB5"),
            Map.entry("Travel", "\u2708\uFE0F"),
            Map.entry("Cooking", "\uD83C\uDF73"),
            Map.entry("Movies & TV", "\uD83C\uDFAC"),
            Map.entry("Science", "\uD83D\uDD2C"),
            Map.entry("Art & Design", "\uD83C\uDFA8"),
            Map.entry("Sports", "\u26BD"),
            Map.entry("Photography", "\uD83D\uDCF7"));

    private final CountryDataProvider countryDataProvider;
    private final CountryRepository countryRepository;
    private final CountryChatRoomRepository countryChatRoomRepository;
    private final RegionDataProvider regionDataProvider;
    private final RegionRepository regionRepository;
    private final RegionChatRoomRepository regionChatRoomRepository;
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
            seedRegions();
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

    private void seedRegions() {
        Map<String, Country> countriesByCode = countryRepository.findAll().stream()
                .collect(Collectors.toMap(Country::getCode, c -> c));
        List<Region> known = regionRepository.findAllWithCountry();
        Map<String, Region> existing = known.stream()
                .collect(Collectors.toMap(r -> r.getCountry().getCode() + "|" + r.getName(), r -> r, (a, b) -> a));
        Set<String> usedCodes = known.stream().map(Region::getCode).filter(Objects::nonNull).collect(Collectors.toSet());

        List<Region> created = new ArrayList<>();
        int tagged = 0;
        for (RegionData data : regionDataProvider.load()) {
            Country country = countriesByCode.get(data.countryCode());
            if (country == null) {
                continue;
            }
            Region region = existing.get(data.countryCode() + "|" + data.name());
            boolean codeFree = data.code() != null && !usedCodes.contains(data.code());
            if (region == null) {
                created.add(new Region(data.name(), country, codeFree ? data.code() : null));
            } else if (region.getCode() == null && codeFree) {
                // A region that already exists (from an earlier version) learns which polygon draws it.
                region.setCode(data.code());
                tagged++;
            }
            if (codeFree) {
                usedCodes.add(data.code());
            }
        }
        regionRepository.saveAll(created);
        if (!created.isEmpty()) {
            log.info("Created {} regions", created.size());
        }
        if (tagged > 0) {
            log.info("Linked {} existing regions to their map polygons", tagged);
        }

        // Every region must have exactly one chat room, also if an earlier run stopped halfway.
        Set<Long> withRoom = regionChatRoomRepository.findAllRegionIds();
        List<RegionChatRoom> rooms = regionRepository.findAll().stream()
                .filter(region -> !withRoom.contains(region.getId()))
                .map(RegionChatRoom::new)
                .toList();
        regionChatRoomRepository.saveAll(rooms);
        if (!rooms.isEmpty()) {
            log.info("Created {} region chat rooms", rooms.size());
        }
    }

    private void seedCategories() {
        CATEGORIES.forEach((name, description) -> {
            Category category = categoryRepository.findByName(name)
                    .orElseGet(() -> categoryRepository.save(new Category(name, description)));
            if (category.getEmoji() == null && category.getImageUrl() == null) {
                category.setEmoji(DEFAULT_EMOJI.get(name));
            }
            if (!interestChatRoomRepository.existsByCategoryAndCountryIsNull(category)) {
                interestChatRoomRepository.save(new InterestChatRoom(category, null));
                log.info("Created interest chat room for {}", name);
            }
        });
    }
}
