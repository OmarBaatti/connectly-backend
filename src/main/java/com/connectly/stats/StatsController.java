package com.connectly.stats;

import com.connectly.chat.RoomType;
import com.connectly.security.AuthenticatedUser;
import com.connectly.stats.StatsResponses.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Statistics any logged-in user can see: public aggregates plus their own numbers. */
@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    @GetMapping("/rooms/top")
    public List<RoomActivity> topRooms(
            @RequestParam(defaultValue = "7") @Min(1) @Max(90) int days,
            @RequestParam(required = false) RoomType type,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int limit) {
        return statsService.topRooms(days, type, limit);
    }

    @GetMapping("/rooms/{roomId}/activity")
    public List<DailyPoint> roomActivity(
            @PathVariable Long roomId,
            @RequestParam(defaultValue = "30") @Min(1) @Max(90) int days) {
        return statsService.roomActivity(roomId, days);
    }

    @GetMapping("/users/top")
    public List<UserActivity> topUsers(
            @RequestParam(defaultValue = "7") @Min(1) @Max(90) int days,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int limit) {
        return statsService.topUsers(days, limit);
    }

    @GetMapping("/countries")
    public List<CountryStat> countries(@RequestParam(defaultValue = "20") @Min(1) @Max(250) int limit) {
        return statsService.countries(limit);
    }

    @GetMapping("/me")
    public MyStats mine(@AuthenticationPrincipal AuthenticatedUser principal) {
        return statsService.mine(principal.id());
    }
}
