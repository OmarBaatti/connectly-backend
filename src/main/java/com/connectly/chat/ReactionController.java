package com.connectly.chat;

import com.connectly.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class ReactionController {

    private final ReactionService reactionService;

    public record ReactionRequest(@NotBlank @Size(max = 16) String emoji) {
    }

    @GetMapping("/api/reactions")
    public List<String> allowed() {
        return reactionService.allowed();
    }

    @PutMapping("/api/rooms/{roomId}/messages/{messageId}/reactions")
    public List<ReactionCount> addToRoomMessage(@AuthenticationPrincipal AuthenticatedUser principal,
                                                @PathVariable Long roomId, @PathVariable Long messageId,
                                                @Valid @RequestBody ReactionRequest request) {
        return reactionService.addToRoomMessage(principal.id(), roomId, messageId, request.emoji());
    }

    @DeleteMapping("/api/rooms/{roomId}/messages/{messageId}/reactions")
    public List<ReactionCount> removeFromRoomMessage(@AuthenticationPrincipal AuthenticatedUser principal,
                                                     @PathVariable Long roomId, @PathVariable Long messageId,
                                                     @RequestParam @NotBlank @Size(max = 16) String emoji) {
        return reactionService.removeFromRoomMessage(principal.id(), roomId, messageId, emoji);
    }

    @PutMapping("/api/conversations/{conversationId}/messages/{messageId}/reactions")
    public List<ReactionCount> addToDirectMessage(@AuthenticationPrincipal AuthenticatedUser principal,
                                                  @PathVariable Long conversationId, @PathVariable Long messageId,
                                                  @Valid @RequestBody ReactionRequest request) {
        return reactionService.addToDirectMessage(principal.id(), conversationId, messageId, request.emoji());
    }

    @DeleteMapping("/api/conversations/{conversationId}/messages/{messageId}/reactions")
    public List<ReactionCount> removeFromDirectMessage(@AuthenticationPrincipal AuthenticatedUser principal,
                                                       @PathVariable Long conversationId, @PathVariable Long messageId,
                                                       @RequestParam @NotBlank @Size(max = 16) String emoji) {
        return reactionService.removeFromDirectMessage(principal.id(), conversationId, messageId, emoji);
    }
}
