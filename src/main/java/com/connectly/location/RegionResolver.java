package com.connectly.location;

import com.connectly.chat.RegionChatRoom;
import com.connectly.chat.RegionChatRoomRepository;
import com.connectly.geo.Country;
import com.connectly.geo.Region;
import com.connectly.geo.RegionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Maps a region name coming from the geocoder onto a seeded region. Names differ between
 * sources ("Île-de-France" / "Ile de France", "Province of Milan" / "Milan"), so both sides are
 * normalised first. A region that is not in the seeded list is created together with its chat
 * room, so every region always has exactly one.
 */
@Component
@RequiredArgsConstructor
public class RegionResolver {

    private static final String WORDS = "province|metropolitan city|state|region|county|department|prefecture|governorate";

    private final RegionRepository regionRepository;
    private final RegionChatRoomRepository regionChatRoomRepository;

    /** Returns null when the geocoder gave no region name. */
    @Transactional
    public Region resolve(Country country, String regionName) {
        if (regionName == null || regionName.isBlank()) {
            return null;
        }
        String key = normalize(regionName);
        return regionRepository.findByCountry(country).stream()
                .filter(region -> normalize(region.getName()).equals(key))
                .findFirst()
                .orElseGet(() -> create(country, regionName.trim()));
    }

    private Region create(Country country, String name) {
        Region region = regionRepository.save(new Region(name, country));
        regionChatRoomRepository.save(new RegionChatRoom(region));
        return region;
    }

    static String normalize(String name) {
        String text = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .trim();
        text = text.replaceAll("^(" + WORDS + ") of ", "").replaceAll(" (" + WORDS + ")$", "");
        return text.replaceAll("[^a-z0-9]", "");
    }
}
