package com.connectly.chat;

import org.springframework.data.jpa.repository.JpaRepository;

public interface GlobalChatRoomRepository extends JpaRepository<GlobalChatRoom, Long> {
}
