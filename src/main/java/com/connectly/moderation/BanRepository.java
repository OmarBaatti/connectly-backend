package com.connectly.moderation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BanRepository extends JpaRepository<Ban, Long> {

    boolean existsByUserIdAndLiftedAtIsNull(Long userId);

    List<Ban> findByUserIdAndLiftedAtIsNull(Long userId);

    @EntityGraph(attributePaths = {"user", "bannedBy"})
    Page<Ban> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "bannedBy"})
    Page<Ban> findByLiftedAtIsNullOrderByCreatedAtDescIdDesc(Pageable pageable);
}
