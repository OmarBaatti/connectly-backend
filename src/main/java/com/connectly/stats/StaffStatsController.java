package com.connectly.stats;

import com.connectly.stats.StatsResponses.AdminOverview;
import com.connectly.stats.StatsResponses.ModerationOverview;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dashboards for staff; access is enforced by the URL rules in SecurityConfig. */
@RestController
@RequiredArgsConstructor
public class StaffStatsController {

    private final StatsService statsService;

    /** Moderators and admins: the report backlog, sanctions and who is doing the work. */
    @GetMapping("/api/moderation/stats")
    public ModerationOverview moderation() {
        return statsService.moderation();
    }

    /** Admins only: platform-wide totals and 30-day growth. */
    @GetMapping("/api/admin/stats")
    public AdminOverview admin() {
        return statsService.admin();
    }
}
