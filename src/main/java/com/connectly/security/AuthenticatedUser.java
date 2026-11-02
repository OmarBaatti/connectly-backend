package com.connectly.security;

import com.connectly.user.Role;

/** The principal stored in the security context; inject with {@code @AuthenticationPrincipal}. */
public record AuthenticatedUser(Long id, String email, Role role) {
}
