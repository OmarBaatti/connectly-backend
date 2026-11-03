package com.connectly.ratelimit;

import com.connectly.common.AuditLog;
import com.connectly.ratelimit.RateLimiter.Decision;
import com.connectly.security.AuthenticatedUser;
import com.connectly.security.RestErrorHandlers;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Applies {@link RateLimitRules} to API requests. It runs right after the JWT filter so it can
 * tell logged-in users apart; preflight requests are never counted.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter limiter;
    private final RateLimitProperties properties;
    private final RestErrorHandlers errors;
    private final List<RateLimitRules.Rule> rules = RateLimitRules.defaults();

    public RateLimitFilter(RateLimiter limiter, RateLimitProperties properties, RestErrorHandlers errors) {
        this.limiter = limiter;
        this.properties = properties;
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.enabled()
                || HttpMethod.OPTIONS.name().equals(request.getMethod())
                || !(request.getRequestURI().startsWith("/api/") || request.getRequestURI().equals("/graphql"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        PathContainer path = PathContainer.parsePath(request.getRequestURI());
        String address = ClientAddress.of(request, properties.trustForwardHeaders());
        String user = authenticatedUserId();

        for (RateLimitRules.Rule rule : rules) {
            if (!rule.matches(request.getMethod(), path)) {
                continue;
            }
            String client = rule.scope() == RateLimitRules.Scope.USER && user != null ? "user:" + user : "ip:" + address;
            Decision decision = limiter.tryAcquire(rule.name() + "|" + client, rule.limit(), rule.window());
            if (!decision.allowed()) {
                AuditLog.warn("RATE_LIMITED", "rule", rule.name(), "client", client);
                errors.tooManyRequests(request, response, decision.retryAfterSeconds());
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private String authenticatedUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return String.valueOf(user.id());
        }
        return null;
    }
}
