package com.connectly.social;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

    /** The relationship between two users, whoever asked whom. */
    @Query("""
            select f from Friendship f
            where (f.requester.id = :a and f.addressee.id = :b) or (f.requester.id = :b and f.addressee.id = :a)""")
    Optional<Friendship> findBetween(@Param("a") Long a, @Param("b") Long b);

    @Query(value = """
            select f from Friendship f join fetch f.requester join fetch f.addressee
            where f.status = com.connectly.social.FriendshipStatus.ACCEPTED
              and (f.requester.id = :userId or f.addressee.id = :userId)
            order by f.acceptedAt desc, f.id desc""",
            countQuery = """
            select count(f) from Friendship f
            where f.status = com.connectly.social.FriendshipStatus.ACCEPTED
              and (f.requester.id = :userId or f.addressee.id = :userId)""")
    Page<Friendship> findFriends(@Param("userId") Long userId, Pageable pageable);

    @Query(value = """
            select f from Friendship f join fetch f.requester join fetch f.addressee
            where f.status = com.connectly.social.FriendshipStatus.PENDING and f.addressee.id = :userId
            order by f.createdAt desc, f.id desc""",
            countQuery = """
            select count(f) from Friendship f
            where f.status = com.connectly.social.FriendshipStatus.PENDING and f.addressee.id = :userId""")
    Page<Friendship> findIncoming(@Param("userId") Long userId, Pageable pageable);

    @Query(value = """
            select f from Friendship f join fetch f.requester join fetch f.addressee
            where f.status = com.connectly.social.FriendshipStatus.PENDING and f.requester.id = :userId
            order by f.createdAt desc, f.id desc""",
            countQuery = """
            select count(f) from Friendship f
            where f.status = com.connectly.social.FriendshipStatus.PENDING and f.requester.id = :userId""")
    Page<Friendship> findOutgoing(@Param("userId") Long userId, Pageable pageable);
}
