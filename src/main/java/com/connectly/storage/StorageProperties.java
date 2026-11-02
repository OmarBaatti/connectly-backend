package com.connectly.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bound from {@code app.storage.*}; {@code publicBaseUrl} is the address clients use to reach
 * this server, needed to build absolute URLs for locally stored images.
 */
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(String provider, String localDir, String publicBaseUrl) {
}
