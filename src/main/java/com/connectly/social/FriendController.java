package com.connectly.social;

import com.connectly.common.PageResponse;
import com.connectly.security.AuthenticatedUser;
import com.connectly.social.FriendRequestResponse.Direction;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/friends")
@RequiredArgsConstructor
public class FriendController {

    private final FriendService friendService;

    public record SendRequest(@NotNull @Min(1) Long userId) {
    }

    @GetMapping
    public PageResponse<FriendResponse> friends(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return friendService.friends(principal.id(), page, size);
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfriend(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long userId) {
        friendService.unfriend(principal.id(), userId);
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public FriendRequestResponse send(@AuthenticationPrincipal AuthenticatedUser principal,
                                      @Valid @RequestBody SendRequest request) {
        return friendService.sendRequest(principal.id(), request.userId());
    }

    @GetMapping("/requests")
    public PageResponse<FriendRequestResponse> requests(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(defaultValue = "INCOMING") Direction direction,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return friendService.requests(principal.id(), direction, page, size);
    }

    @PostMapping("/requests/{requestId}/accept")
    public FriendRequestResponse accept(@AuthenticationPrincipal AuthenticatedUser principal,
                                        @PathVariable Long requestId) {
        return friendService.accept(principal.id(), requestId);
    }

    @DeleteMapping("/requests/{requestId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelOrDecline(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long requestId) {
        friendService.cancelOrDecline(principal.id(), requestId);
    }
}
