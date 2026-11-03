package com.connectly.config;

import com.connectly.moderation.BanRepository;
import com.connectly.presence.PresenceService;
import com.connectly.ratelimit.RateLimitFilter;
import com.connectly.ratelimit.RateLimitProperties;
import com.connectly.ratelimit.RateLimiter;
import com.connectly.security.JwtAuthenticationFilter;
import com.connectly.security.JwtService;
import com.connectly.security.RestErrorHandlers;
import com.connectly.user.Role;
import com.connectly.user.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.HeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.util.matcher.RequestMatchers;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * Stateless JWT security. URL rules cover the coarse cases (public, moderation, admin); finer
 * rules live in the services. Also configures CORS, security headers and rate limiting.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** API responses never need to load anything, so the policy forbids everything. */
    private static final String API_CONTENT_SECURITY_POLICY = "default-src 'none'; frame-ancestors 'none'";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, UserRepository userRepository,
                                            BanRepository banRepository, RestErrorHandlers errorHandlers,
                                            RateLimiter rateLimiter, RateLimitProperties rateLimitProperties,
                                            PresenceService presence)
            throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
                        .addHeaderWriter(contentSecurityPolicy())
                        .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy",
                                "geolocation=(), camera=(), microphone=()")))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(errorHandlers)
                        .accessDeniedHandler(errorHandlers))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/ws").permitAll()
                .requestMatchers(HttpMethod.GET, "/files/**", "/graphiql", "/graphiql/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login",
                                "/api/auth/refresh", "/api/auth/logout").permitAll()
                        .requestMatchers("/api/admin/**").hasRole(Role.ADMIN.name())
                        .requestMatchers("/api/moderation/**").hasAnyRole(Role.MODERATOR.name(), Role.ADMIN.name())
                        .anyRequest().authenticated())
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, userRepository, banRepository, presence),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new RateLimitFilter(rateLimiter, rateLimitProperties, errorHandlers),
                        JwtAuthenticationFilter.class);
        return http.build();
    }

    /** The strict policy everywhere except the Swagger UI and GraphiQL pages, which need scripts and styles. */
    private HeaderWriter contentSecurityPolicy() {
        var swagger = RequestMatchers.anyOf(
                PathPatternRequestMatcher.withDefaults().matcher("/swagger-ui/**"),
                PathPatternRequestMatcher.withDefaults().matcher("/swagger-ui.html"),
                PathPatternRequestMatcher.withDefaults().matcher("/graphiql/**"),
                PathPatternRequestMatcher.withDefaults().matcher("/graphiql"));
        return new DelegatingRequestMatcherHeaderWriter(RequestMatchers.not(swagger),
                new StaticHeadersWriter("Content-Security-Policy", API_CONTENT_SECURITY_POLICY));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
