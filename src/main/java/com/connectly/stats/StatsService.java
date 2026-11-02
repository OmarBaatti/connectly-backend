package com.connectly.stats;

import com.connectly.chat.RoomType;
import com.connectly.common.NotFoundException;
import com.connectly.stats.StatsResponses.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StatsService {

    private final StatsRepository stats;

    /** The most active rooms over the last {@code days} days (a rolling window of 24-hour days). */
    public List<RoomActivity> topRooms(int days, RoomType type, int limit) {
        return stats.topRooms(now().minusDays(days), type, limit);
    }

    /** Messages and distinct authors per day for one room, today included; quiet days show zeros. */
    public List<DailyPoint> roomActivity(Long roomId, int days) {
        if (!stats.roomExists(roomId)) {
            throw new NotFoundException("Room not found");
        }
        LocalDate today = now().toLocalDate();
        return stats.roomDaily(roomId, today.minusDays(days - 1L), today);
    }

    public List<UserActivity> topUsers(int days, int limit) {
        return stats.topUsers(now().minusDays(days), limit);
    }

    public List<CountryStat> countries(int limit) {
        return stats.countries(limit);
    }

    public MyStats mine(Long userId) {
        return stats.myStats(userId);
    }

    public ModerationOverview moderation() {
        OffsetDateTime now = now();
        return stats.moderationOverview(now.minusDays(7), now.minusDays(30));
    }

    public AdminOverview admin() {
        OffsetDateTime now = now();
        LocalDate today = now.toLocalDate();
        return stats.adminOverview(now.minusHours(24), now.minusDays(7), now.minusDays(30),
                today.minusDays(29), today);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }
}
