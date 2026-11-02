package com.connectly.chat;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ReactionRepository extends JpaRepository<Reaction, Long> {

    boolean existsByMessageIdAndUserIdAndEmoji(Long messageId, Long userId, String emoji);

    @Modifying
    @Query("delete from Reaction r where r.message.id = :messageId and r.user.id = :userId and r.emoji = :emoji")
    int removeReaction(@Param("messageId") Long messageId, @Param("userId") Long userId, @Param("emoji") String emoji);

    /** One row per (message, emoji) with the total and how many of them are the viewer's. */
    @Query("""
            select r.message.id as messageId, r.emoji as emoji, count(r) as total,
                   sum(case when r.user.id = :viewerId then 1 else 0 end) as mine
            from Reaction r
            where r.message.id in :messageIds
            group by r.message.id, r.emoji
            order by min(r.id)""")
    List<ReactionRow> summarize(@Param("messageIds") Collection<Long> messageIds, @Param("viewerId") Long viewerId);

    interface ReactionRow {
        Long getMessageId();

        String getEmoji();

        Long getTotal();

        Long getMine();
    }
}
