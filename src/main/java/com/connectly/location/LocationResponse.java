package com.connectly.location;

import com.connectly.user.LocationMode;

import java.time.Instant;

/**
 * The owner's own view of their location settings. {@code latitude} / {@code longitude} are the
 * stored shifted point, never the real position, which no endpoint returns.
 */
public record LocationResponse(
        LocationMode mode,
        String countryCode,
        String countryName,
        String regionName,
        Double latitude,
        Double longitude,
        Instant positionUpdatedAt,
        Instant positionChangeAllowedAfter) {
}
