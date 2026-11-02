package com.connectly.location;

/** Turns coordinates into a country and region. Kept as an interface so tests can replace it. */
public interface ReverseGeocoder {

    /**
     * @throws com.connectly.common.BadRequestException       if the position is not in any country (e.g. open sea)
     * @throws com.connectly.common.ServiceUnavailableException if the geocoding service cannot be reached
     */
    ResolvedPlace reverse(GeoPoint point);
}
