package com.connectly.chat;

import com.connectly.common.CursorPage;
import com.connectly.common.PageResponse;
import com.connectly.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/conversations")
@RequiredArgsConstructor
public class ConversationController {

    private final DirectMessageService service;

    public record OpenRequest(@NotNull @Min(1) Long userId) {
    }

    /** 201 when the conversation is new, 200 when it already existed. */
    @PostMapping
    public ResponseEntity<ConversationResponse> open(@AuthenticationPrincipal AuthenticatedUser principal,
                                                     @Valid @RequestBody OpenRequest request) {
        DirectMessageService.Opened opened = service.open(principal.id(), request.userId());
        return ResponseEntity.status(opened.created() ? HttpStatus.CREATED : HttpStatus.OK).body(opened.conversation());
    }

    @GetMapping
    public PageResponse<ConversationResponse> inbox(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.inbox(principal.id(), page, size);
    }

    @GetMapping("/{conversationId}/messages")
    public CursorPage<DirectMessageResponse> list(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable Long conversationId,
            @RequestParam(required = false) @Min(1) Long before,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
        return service.list(principal.id(), conversationId, before, size);
    }

    /** Marks the conversation as read for the caller, which clears its unread count. */
    @PostMapping("/{conversationId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long conversationId) {
        service.markRead(principal.id(), conversationId);
    }

    @PostMapping("/{conversationId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public DirectMessageResponse post(@AuthenticationPrincipal AuthenticatedUser principal,
                                      @PathVariable Long conversationId,
                                      @Valid @RequestBody MessageContentRequest request) {
        return service.post(principal.id(), conversationId, request.content(), request.replyToId());
    }

    @PatchMapping("/{conversationId}/messages/{messageId}")
    public DirectMessageResponse edit(@AuthenticationPrincipal AuthenticatedUser principal,
                                      @PathVariable Long conversationId, @PathVariable Long messageId,
                                      @Valid @RequestBody MessageContentRequest request) {
        return service.edit(principal.id(), conversationId, messageId, request.content());
    }

    @DeleteMapping("/{conversationId}/messages/{messageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser principal,
                       @PathVariable Long conversationId, @PathVariable Long messageId) {
        service.delete(principal.id(), conversationId, messageId);
    }
}
