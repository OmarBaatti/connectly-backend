package com.connectly.location;

import com.connectly.user.LocationMode;

/**
 * What other users may see. {@code SHIFTED}: country, region and the shifted point.
 * {@code REGION_ONLY}: country and region, coordinates null. Anonymous users have no
 * {@code PublicLocation} at all.
 */
public record PublicLocation(
        LocationMode mode,
        String countryCode,
        String countryName,
        String regionName,
        Double latitude,
        Double longitude) {
}
