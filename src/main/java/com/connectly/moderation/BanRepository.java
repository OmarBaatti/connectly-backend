package com.connectly.moderation;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BanRepository extends JpaRepository<Ban, Long> {

    boolean existsByUserIdAndLiftedAtIsNull(Long userId);
}
