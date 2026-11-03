package com.connectly.moderation;

import com.connectly.common.PlainText;
import com.connectly.common.PageResponse;
import com.connectly.security.AuthenticatedUser;
import com.connectly.user.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Everything under {@code /api/moderation} needs the MODERATOR or ADMIN role (see SecurityConfig). */
@RestController
@RequestMapping("/api/moderation")
@RequiredArgsConstructor
public class ModerationController {

    public static final int MAX_MUTE_MINUTES = 30 * 24 * 60;

    public record MuteRequest(
            @NotNull @Min(1) @Max(MAX_MUTE_MINUTES) Integer durationMinutes,
            @Size(max = 500) @PlainText String reason) {
    }

    public record BanRequest(@Size(max = 500) @PlainText String reason) {
    }

    public record ResolveRequest(Boolean deleteMessage) {
    }

    private final SanctionService sanctionService;
    private final ReportModerationService reportService;
    private final ModUserQueryRepository userQueries;

    // --- finding users ---------------------------------------------------------------------

    @GetMapping("/users")
    public PageResponse<ModUserView> users(
            @RequestParam(required = false) @Size(max = 50) @PlainText String q,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean banned,
            @RequestParam(required = false) Boolean reported,
            @RequestParam(defaultValue = "USERNAME") UserSort sort,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return userQueries.search(q, role, banned, reported, sort, page, size);
    }

    // --- mutes -----------------------------------------------------------------------------

    @PostMapping("/users/{userId}/mutes")
    @ResponseStatus(HttpStatus.CREATED)
    public MuteResponse mute(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable Long userId,
                             @Valid @RequestBody MuteRequest request) {
        return sanctionService.mute(actor, userId, request.durationMinutes(), request.reason());
    }

    @DeleteMapping("/users/{userId}/mutes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void liftMute(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable Long userId) {
        sanctionService.liftMute(actor, userId);
    }

    @GetMapping("/mutes")
    public PageResponse<MuteResponse> mutes(
            @RequestParam(defaultValue = "true") boolean activeOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return sanctionService.mutes(activeOnly, page, size);
    }

    // --- bans ------------------------------------------------------------------------------

    @PostMapping("/users/{userId}/ban")
    @ResponseStatus(HttpStatus.CREATED)
    public BanResponse ban(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable Long userId,
                           @Valid @RequestBody(required = false) BanRequest request) {
        return sanctionService.ban(actor, userId, request == null ? null : request.reason());
    }

    @DeleteMapping("/users/{userId}/ban")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unban(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable Long userId) {
        sanctionService.unban(actor, userId);
    }

    @GetMapping("/bans")
    public PageResponse<BanResponse> bans(
            @RequestParam(defaultValue = "true") boolean activeOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return sanctionService.bans(activeOnly, page, size);
    }

    // --- reports ---------------------------------------------------------------------------

    @GetMapping("/reports")
    public PageResponse<ReportDetailResponse> reports(
            @RequestParam(defaultValue = "OPEN") ReportStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return reportService.list(status, page, size);
    }

    @GetMapping("/reports/{reportId}")
    public ReportDetailResponse report(@PathVariable Long reportId) {
        return reportService.get(reportId);
    }

    @PostMapping("/reports/{reportId}/resolve")
    public ReportDetailResponse resolve(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable Long reportId,
                                        @RequestBody(required = false) ResolveRequest request) {
        boolean delete = request != null && Boolean.TRUE.equals(request.deleteMessage());
        return reportService.resolve(actor, reportId, delete);
    }

    @PostMapping("/reports/{reportId}/dismiss")
    public ReportDetailResponse dismiss(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable Long reportId) {
        return reportService.dismiss(actor, reportId);
    }
}
