package com.connectly.location;

/** Where a position is, as answered by the geocoding service. {@code regionName} may be null. */
public record ResolvedPlace(String countryCode, String regionName) {
}
