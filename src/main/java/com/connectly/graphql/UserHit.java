package com.connectly.graphql;

/** A person found by the search query. */
public record UserHit(Long id, String username, String profileImageUrl) {
}
