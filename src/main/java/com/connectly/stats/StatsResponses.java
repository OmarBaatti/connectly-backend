package com.connectly.stats;

import com.connectly.chat.RoomType;
import com.connectly.user.LocationMode;
import com.connectly.user.Role;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Response shapes of the statistics endpoints. */
public final class StatsResponses {

    private StatsResponses() {
    }

    /** One room in the "most active" ranking. */
    public record RoomActivity(Long id, String name, RoomType type, long messages, long authors, Instant lastMessageAt) {
    }

    /** One day of a time series; days with no activity are present with zeros. */
    public record DailyPoint(LocalDate date, long messages, long authors) {
    }

    /** A day and a plain count, for growth series. */
    public record DailyCount(LocalDate date, long count) {
    }

    public record UserActivity(Long id, String username, String profileImageUrl, long messages, long rooms) {
    }

    /** Community size and chat volume per country. Only users who show a location are counted. */
    public record CountryStat(String code, String name, String flagUrl, long users, long messages) {
    }

    public record FavoriteRoom(Long id, String name, long messages) {
    }

    public record EmojiCount(String emoji, long count) {
    }

    public record MyStats(
            long roomMessages,
            long directMessages,
            long reactionsGiven,
            long reactionsReceived,
            long friends,
            Instant firstMessageAt,
            List<FavoriteRoom> favoriteRooms,
            List<EmojiCount> reactionsReceivedByEmoji) {
    }

    public record ReportedUser(Long id, String username, long openReports) {
    }

    public record ModeratorWorkload(Long id, String username, long reportsClosed) {
    }

    public record ModerationOverview(
            long openReports,
            Instant oldestOpenReportAt,
            long reportsOpenedLast7Days,
            long reportsClosedLast7Days,
            Double averageResolutionHours,
            long activeMutes,
            long activeBans,
            long mutesLast7Days,
            long bansLast7Days,
            List<ReportedUser> mostReportedUsers,
            List<ModeratorWorkload> workloadLast30Days) {
    }

    public record AdminOverview(
            long totalUsers,
            long newUsersLast7Days,
            long newUsersLast30Days,
            Map<Role, Long> usersByRole,
            Map<LocationMode, Long> usersByLocationMode,
            long bannedUsers,
            long roomMessages,
            long directMessages,
            long messagesLast24Hours,
            long messagesLast7Days,
            long reactions,
            long friendships,
            long conversations,
            long rooms,
            long roomsWithMessages,
            List<DailyCount> newUsersPerDay,
            List<DailyCount> messagesPerDay) {
    }
}
