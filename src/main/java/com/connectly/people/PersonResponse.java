package com.connectly.people;

import com.connectly.social.Relationship;

/**
 * One row of the people list: only what a stranger may see. The place appears for people who share their country
 * (modes SHIFTED and REGION_ONLY), the point and distance only for people with a shifted pin, and {@code online}
 * only for people who let others see it.
 */
public record PersonResponse(
        Long id,
        String username,
        String firstName,
        String profileImageUrl,
        String countryCode,
        String countryName,
        String regionName,
        Double latitude,
        Double longitude,
        Double distanceKm,
        boolean online,
        Relationship relationship) {
}
