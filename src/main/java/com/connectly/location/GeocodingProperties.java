package com.connectly.location;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code userAgent} is required by the Nominatim usage policy and should identify the app. */
@ConfigurationProperties(prefix = "app.geocoding")
public record GeocodingProperties(String baseUrl, String userAgent) {
}
