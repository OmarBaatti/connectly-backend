package com.connectly.zone;

/** A country as the map needs it: which chat it opens, and how many of its regions have a polygon on the map. */
public record ZoneCountryResponse(String code, String name, Long roomId, long mappedRegions) {
}
