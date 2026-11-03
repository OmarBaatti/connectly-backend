package com.connectly.account;

import com.connectly.auth.RefreshTokenService;
import com.connectly.common.AuditLog;
import com.connectly.common.BadRequestException;
import com.connectly.common.ConflictException;
import com.connectly.common.ForbiddenException;
import com.connectly.common.NotFoundException;
import com.connectly.moderation.BanRepository;
import com.connectly.storage.ImageKind;
import com.connectly.storage.ImageStorage;
import com.connectly.user.Role;
import com.connectly.user.User;
import com.connectly.user.UserLocation;
import com.connectly.user.UserLocationRepository;
import com.connectly.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Downloading and deleting one's own data.
 *
 * <p>Deleting an account removes the person, not the rows others depend on: their messages stay in place as
 * "[deleted]" so conversations, reports and moderation history keep making sense, but nothing they wrote, their name,
 * email, picture, location, friends or reactions is kept. The row itself is rewritten to a stub that nobody can log
 * in to and nobody can find.
 */
@Service
@RequiredArgsConstructor
public class AccountService {

    static final String REMOVED_TEXT = "[deleted]";

    private final UserRepository users;
    private final UserLocationRepository locations;
    private final BanRepository bans;
    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokens;
    private final ImageStorage imageStorage;

    @Transactional(readOnly = true)
    public AccountExport export(Long userId) {
        User user = find(userId);
        return new AccountExport(
                Instant.now(),
                new AccountExport.Profile(user.getId(), user.getEmail(), user.getUsername(), user.getFirstName(), user.getLastName(),
                        user.getRole(), user.getRegisteredAt(), user.getProfileImageUrl(), user.isListed(), user.isShowOnline(),
                        user.isAllowStrangerMessages()),
                locations.findByUserId(userId).map(AccountService::toExport).orElse(null),
                friends(userId),
                roomMessages(userId),
                directMessages(userId),
                reactions(userId));
    }

    private static AccountExport.Location toExport(UserLocation l) {
        return new AccountExport.Location(l.getMode(),
                l.getCountry() == null ? null : l.getCountry().getCode(),
                l.getCountry() == null ? null : l.getCountry().getName(),
                l.getRegion() == null ? null : l.getRegion().getName(),
                l.getRealLatitude(), l.getRealLongitude(), l.getPublicLatitude(), l.getPublicLongitude(), l.getUpdatedAt());
    }

    private List<AccountExport.Friend> friends(Long me) {
        return jdbc.sql("""
                        SELECT o.username, f.status,
                               CASE WHEN f.requester_id = :me THEN 'OUTGOING' ELSE 'INCOMING' END AS direction,
                               COALESCE(f.accepted_at, f.created_at) AS since
                        FROM friendships f
                        JOIN users o ON o.id = CASE WHEN f.requester_id = :me THEN f.addressee_id ELSE f.requester_id END
                        WHERE f.requester_id = :me OR f.addressee_id = :me
                        ORDER BY since
                        """)
                .param("me", me)
                .query((rs, n) -> new AccountExport.Friend(rs.getString("username"), rs.getString("status"), rs.getString("direction"), instant(rs.getTimestamp("since"))))
                .list();
    }

    private List<AccountExport.RoomMessage> roomMessages(Long me) {
        return jdbc.sql("""
                        SELECT m.id, r.name, m.content, m.created_at, m.edited_at, m.deleted
                        FROM messages m
                        JOIN room_messages rm ON rm.id = m.id
                        JOIN chat_rooms r ON r.id = rm.room_id
                        WHERE m.sender_id = :me
                        ORDER BY m.created_at
                        """)
                .param("me", me)
                .query((rs, n) -> new AccountExport.RoomMessage(rs.getLong("id"), rs.getString("name"), rs.getString("content"),
                        instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("edited_at")), rs.getBoolean("deleted")))
                .list();
    }

    private List<AccountExport.DirectMessage> directMessages(Long me) {
        return jdbc.sql("""
                        SELECT m.id, o.username, m.content, m.created_at, m.edited_at, m.deleted
                        FROM messages m
                        JOIN direct_messages dm ON dm.id = m.id
                        JOIN conversations c ON c.id = dm.conversation_id
                        JOIN users o ON o.id = CASE WHEN c.user_one_id = :me THEN c.user_two_id ELSE c.user_one_id END
                        WHERE m.sender_id = :me
                        ORDER BY m.created_at
                        """)
                .param("me", me)
                .query((rs, n) -> new AccountExport.DirectMessage(rs.getLong("id"), rs.getString("username"), rs.getString("content"),
                        instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("edited_at")), rs.getBoolean("deleted")))
                .list();
    }

    private List<AccountExport.Reaction> reactions(Long me) {
        return jdbc.sql("SELECT message_id, emoji, created_at FROM reactions WHERE user_id = :me ORDER BY created_at")
                .param("me", me)
                .query((rs, n) -> new AccountExport.Reaction(rs.getLong("message_id"), rs.getString("emoji"), instant(rs.getTimestamp("created_at"))))
                .list();
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    /**
     * Deletes the caller's account after they confirm with their password. Admins cannot do it themselves (the
     * platform must always have one; another admin demotes them first), and neither can someone who is banned, so a
     * ban cannot be shed by leaving.
     */
    @Transactional
    public void delete(Long userId, String password) {
        User user = find(userId);
        if (user.getDeletedAt() != null) {
            throw new NotFoundException("User not found");
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BadRequestException("The password is incorrect");
        }
        if (user.getRole() == Role.ADMIN) {
            throw new ConflictException("Admins cannot delete their own account. Ask another admin to change your role first");
        }
        if (bans.existsByUserIdAndLiftedAtIsNull(userId)) {
            throw new ForbiddenException("A banned account cannot be deleted");
        }

        if (user.getProfileImageUrl() != null) {
            imageStorage.delete(ImageKind.PROFILE, userId, user.getProfileImageUrl());
        }
        refreshTokens.revokeAll(userId);

        jdbc.sql("UPDATE messages SET content = :text, deleted = true WHERE sender_id = :id")
                .param("text", REMOVED_TEXT).param("id", userId).update();
        jdbc.sql("DELETE FROM user_interests WHERE user_id = :id").param("id", userId).update();
        jdbc.sql("DELETE FROM reactions WHERE user_id = :id").param("id", userId).update();
        jdbc.sql("DELETE FROM friendships WHERE requester_id = :id OR addressee_id = :id").param("id", userId).update();
        jdbc.sql("DELETE FROM user_locations WHERE user_id = :id").param("id", userId).update();
        // The stub keeps its id, so moderation history and reports still point at something; nothing else of the person stays.
        jdbc.sql("""
                        UPDATE users SET email = :email, username = :username, password_hash = :hash,
                                         first_name = 'Deleted', last_name = 'user', profile_image_url = NULL,
                                         listed = false, show_online = false, role = 'USER', deleted_at = now()
                        WHERE id = :id
                        """)
                .param("email", "deleted-" + userId + "@deleted.invalid")
                .param("username", "deleted-" + userId)
                .param("hash", passwordEncoder.encode(UUID.randomUUID().toString()))
                .param("id", userId)
                .update();
        AuditLog.info("ACCOUNT_DELETED", "user", userId);
    }

    private User find(Long userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
    }
}
