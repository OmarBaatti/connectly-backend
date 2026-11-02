package com.connectly.chat;

import com.connectly.geo.Region;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RegionChatRoomRepository extends JpaRepository<RegionChatRoom, Long> {

    Optional<RegionChatRoom> findByRegion(Region region);
}
