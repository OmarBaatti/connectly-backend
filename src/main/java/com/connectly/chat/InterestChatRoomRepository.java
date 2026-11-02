package com.connectly.chat;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InterestChatRoomRepository extends JpaRepository<InterestChatRoom, Long> {

    boolean existsByCategoryAndCountryIsNull(Category category);
}
