package com.connectly.location;

public record NearbyUserResponse(
        Long id,
        String username,
        String firstName,
        String profileImageUrl,
        double latitude,
        double longitude,
        double distanceKm) {
}
