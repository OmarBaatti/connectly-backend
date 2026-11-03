package com.connectly.notification;

import com.connectly.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService service;

    /** Unread private messages, friend requests waiting for an answer, and an active mute, if any. */
    @GetMapping("/summary")
    public NotificationSummary summary(@AuthenticationPrincipal AuthenticatedUser principal) {
        return service.summary(principal.id());
    }
}
