package com.connectly.chat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    /** {@code userOneId} must be the smaller id: that is how pairs are stored. */
    Optional<Conversation> findByUserOneIdAndUserTwoId(Long userOneId, Long userTwoId);
}
