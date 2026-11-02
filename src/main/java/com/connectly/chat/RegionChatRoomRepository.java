package com.connectly.chat;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Set;

public interface RegionChatRoomRepository extends JpaRepository<RegionChatRoom, Long> {

    @Query("select rc.region.id from RegionChatRoom rc")
    Set<Long> findAllRegionIds();
}
