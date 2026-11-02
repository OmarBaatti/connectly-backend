package com.connectly.seed;

/** Country fields the app needs, whichever source they came from. */
public record CountryData(
        String code,
        String name,
        String demonym,
        String flagUrl,
        Double latitude,
        Double longitude) {
}
