package com.connectly.chat;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RoomMessageRepository extends JpaRepository<RoomMessage, Long> {

    @Query("""
            select m from RoomMessage m join fetch m.sender
            where m.room.id = :roomId and m.deleted = false
            order by m.id desc""")
    List<RoomMessage> findLatest(@Param("roomId") Long roomId, Pageable pageable);

    @Query("""
            select m from RoomMessage m join fetch m.sender
            where m.room.id = :roomId and m.deleted = false and m.id < :before
            order by m.id desc""")
    List<RoomMessage> findBefore(@Param("roomId") Long roomId, @Param("before") Long before, Pageable pageable);

    /** True if anything was ever written in these rooms, deleted messages included. */
    boolean existsByRoomIdIn(java.util.Collection<Long> roomIds);

    @Query("select m from RoomMessage m join fetch m.sender where m.id = :id and m.room.id = :roomId and m.deleted = false")
    Optional<RoomMessage> findActive(@Param("id") Long id, @Param("roomId") Long roomId);
}
