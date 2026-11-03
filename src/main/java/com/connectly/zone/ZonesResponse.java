package com.connectly.zone;

import java.util.List;

/** Everything the map needs to turn a click on a country into a chat room. */
public record ZonesResponse(Long globalRoomId, List<ZoneCountryResponse> countries) {
}
