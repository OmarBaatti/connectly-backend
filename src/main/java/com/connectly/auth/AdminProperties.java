package com.connectly.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** First admin account, created at startup when both email and password are set. */
@ConfigurationProperties(prefix = "app.admin")
public record AdminProperties(String email, String password, String username) {
}
