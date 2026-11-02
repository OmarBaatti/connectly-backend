package com.connectly.chat;

import com.connectly.geo.Region;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.Set;

public interface RegionChatRoomRepository extends JpaRepository<RegionChatRoom, Long> {

    Optional<RegionChatRoom> findByRegion(Region region);

    @Query("select rc.region.id from RegionChatRoom rc")
    Set<Long> findAllRegionIds();
}
