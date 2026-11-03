package com.connectly.auth;

import com.connectly.common.UnauthorizedException;
import com.connectly.security.AuthenticatedUser;
import com.connectly.user.UserResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final RefreshCookie refreshCookie;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request, HttpServletResponse response) {
        return withCookie(authService.register(request), response);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        return withCookie(authService.login(request), response);
    }

    /** Uses the refresh cookie (no request body) to hand out a new access token and a rotated cookie. */
    @PostMapping("/refresh")
    public AuthResponse refresh(@CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken,
                                HttpServletResponse response) {
        try {
            if (refreshToken == null || refreshToken.isBlank()) {
                throw new UnauthorizedException("Session expired. Please log in again.");
            }
            return withCookie(authService.refresh(refreshToken), response);
        } catch (UnauthorizedException e) {
            refreshCookie.clear(response);      // a dead cookie is not worth sending again
            throw e;
        }
    }

    /** Ends this login session for good. Works without an access token, so an expired one cannot block it. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken,
                       HttpServletResponse response) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            authService.logout(refreshToken);
        }
        refreshCookie.clear(response);
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return authService.currentUser(principal.id());
    }

    private AuthResponse withCookie(AuthSession session, HttpServletResponse response) {
        refreshCookie.attach(response, session.refreshToken());
        return session.response();
    }
}
