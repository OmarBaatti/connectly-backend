package com.connectly.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserLocationRepository extends JpaRepository<UserLocation, Long> {

    Optional<UserLocation> findByUserId(Long userId);

    /** Locations of several users with country and region loaded, in one query. */
    @Query("""
            select l from UserLocation l
            left join fetch l.country left join fetch l.region
            where l.user.id in :userIds""")
    List<UserLocation> findAllWithPlaceByUserIds(@Param("userIds") Collection<Long> userIds);
}
