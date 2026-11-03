package com.connectly.seed;

/**
 * First-level administrative division of a country, from the bundled GeoNames snapshot. {@code code} links it to
 * the polygon that draws it on the map; it is absent for regions that have none.
 */
public record RegionData(String countryCode, String name, String code) {
}
