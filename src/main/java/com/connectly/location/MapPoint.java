package com.connectly.location;

/**
 * One person on the map, for clients that group pins themselves. Only what a stranger on the map may see: the
 * stored shifted point, never a real position.
 */
public record MapPoint(Long id, String username, String profileImageUrl, double latitude, double longitude) {
}
