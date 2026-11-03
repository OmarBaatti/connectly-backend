package com.connectly.interest;

import com.connectly.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users/me/interests")
@RequiredArgsConstructor
public class InterestController {

    public record ReplaceRequest(@NotNull @Size(max = InterestService.MAX_INTERESTS) List<@NotNull Long> categoryIds) {
    }

    private final InterestService service;

    @GetMapping
    public List<InterestResponse> mine(@AuthenticationPrincipal AuthenticatedUser principal) {
        return service.of(principal.id());
    }

    /** Sets the caller's interests to exactly these subjects (an empty list clears them). */
    @PutMapping
    public List<InterestResponse> replace(@AuthenticationPrincipal AuthenticatedUser principal, @Valid @RequestBody ReplaceRequest request) {
        return service.replace(principal.id(), request.categoryIds());
    }
}
