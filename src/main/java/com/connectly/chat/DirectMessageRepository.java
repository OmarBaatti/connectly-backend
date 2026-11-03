package com.connectly.chat;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DirectMessageRepository extends JpaRepository<DirectMessage, Long> {

    @Query("""
            select m from DirectMessage m join fetch m.sender
            where m.conversation.id = :conversationId and m.deleted = false
            order by m.id desc""")
    List<DirectMessage> findLatest(@Param("conversationId") Long conversationId, Pageable pageable);

    @Query("""
            select m from DirectMessage m join fetch m.sender
            where m.conversation.id = :conversationId and m.deleted = false and m.id < :before
            order by m.id desc""")
    List<DirectMessage> findBefore(@Param("conversationId") Long conversationId, @Param("before") Long before,
                                   Pageable pageable);

    boolean existsBySenderIdAndConversationId(Long senderId, Long conversationId);

    @Query("""
            select m from DirectMessage m join fetch m.sender
            where m.id = :id and m.conversation.id = :conversationId and m.deleted = false""")
    Optional<DirectMessage> findActive(@Param("id") Long id, @Param("conversationId") Long conversationId);
}
