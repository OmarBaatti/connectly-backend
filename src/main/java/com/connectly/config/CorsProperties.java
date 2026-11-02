package com.connectly.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Origins (scheme + host + port) of the browser apps allowed to call this API. */
@ConfigurationProperties(prefix = "app.cors")
public record CorsProperties(List<String> allowedOrigins) {
}
