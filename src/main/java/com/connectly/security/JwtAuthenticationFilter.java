package com.connectly.security;

import com.connectly.moderation.BanRepository;
import com.connectly.presence.PresenceService;
import com.connectly.user.User;
import com.connectly.user.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Reads {@code Authorization: Bearer <token>} and, if the token is valid, authenticates the
 * request. The user is reloaded on every request so a role change or a ban applies at once.
 * An invalid token simply leaves the request anonymous; the entry point then answers 401.
 * Not a Spring bean on purpose: it is created in {@link com.connectly.config.SecurityConfig}
 * so it only runs inside the security chain.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final BanRepository banRepository;
    private final PresenceService presence;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository, BanRepository banRepository,
                                   PresenceService presence) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.banRepository = banRepository;
        this.presence = presence;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(PREFIX)) {
            jwtService.parseUserId(header.substring(PREFIX.length()).trim())
                    .flatMap(userRepository::findById)
                    .filter(user -> user.getDeletedAt() == null)
                    .filter(user -> !banRepository.existsByUserIdAndLiftedAtIsNull(user.getId()))
                    .ifPresent(this::authenticate);
        }
        chain.doFilter(request, response);
    }

    private void authenticate(User user) {
        presence.touch(user.getId());
        AuthenticatedUser principal = new AuthenticatedUser(user.getId(), user.getEmail(), user.getRole());
        var authority = new SimpleGrantedAuthority("ROLE_" + user.getRole().name());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of(authority)));
    }
}
