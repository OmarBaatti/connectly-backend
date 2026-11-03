package com.connectly.moderation;

import com.connectly.common.PlainText;
import com.connectly.common.PageResponse;
import com.connectly.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    public record ReportRequest(@NotBlank @Size(max = 500) @PlainText String reason) {
    }

    @PostMapping("/api/rooms/{roomId}/messages/{messageId}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ReportResponse reportRoomMessage(@AuthenticationPrincipal AuthenticatedUser principal,
                                            @PathVariable Long roomId, @PathVariable Long messageId,
                                            @Valid @RequestBody ReportRequest request) {
        return reportService.reportRoomMessage(principal.id(), roomId, messageId, request.reason());
    }

    @PostMapping("/api/conversations/{conversationId}/messages/{messageId}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ReportResponse reportDirectMessage(@AuthenticationPrincipal AuthenticatedUser principal,
                                              @PathVariable Long conversationId, @PathVariable Long messageId,
                                              @Valid @RequestBody ReportRequest request) {
        return reportService.reportDirectMessage(principal.id(), conversationId, messageId, request.reason());
    }

    @GetMapping("/api/reports/mine")
    public PageResponse<ReportResponse> mine(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return reportService.mine(principal.id(), page, size);
    }
}
