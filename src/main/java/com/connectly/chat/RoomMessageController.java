package com.connectly.chat;

import com.connectly.common.CursorPage;
import com.connectly.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rooms/{roomId}/messages")
@RequiredArgsConstructor
public class RoomMessageController {

    private final MessageService messageService;

    @GetMapping
    public CursorPage<MessageResponse> list(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable Long roomId,
            @RequestParam(required = false) @Min(1) Long before,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
        return messageService.list(principal.id(), roomId, before, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse post(@AuthenticationPrincipal AuthenticatedUser principal,
                                @PathVariable Long roomId,
                                @Valid @RequestBody MessageContentRequest request) {
        return messageService.post(principal.id(), roomId, request.content(), request.replyToId());
    }

    @PatchMapping("/{messageId}")
    public MessageResponse edit(@AuthenticationPrincipal AuthenticatedUser principal,
                                @PathVariable Long roomId,
                                @PathVariable Long messageId,
                                @Valid @RequestBody MessageContentRequest request) {
        return messageService.edit(principal.id(), roomId, messageId, request.content());
    }

    @DeleteMapping("/{messageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser principal,
                       @PathVariable Long roomId,
                       @PathVariable Long messageId) {
        messageService.delete(principal, roomId, messageId);
    }
}
