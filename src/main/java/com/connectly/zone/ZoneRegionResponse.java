package com.connectly.zone;

/** A region with a polygon on the map. {@code code} is the polygon's code in the map data. */
public record ZoneRegionResponse(String code, String name, Long roomId) {
}
