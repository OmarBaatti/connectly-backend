package com.connectly.moderation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageReportRepository extends JpaRepository<MessageReport, Long> {

    boolean existsByMessageIdAndReporterIdAndStatus(Long messageId, Long reporterId, ReportStatus status);

    Page<MessageReport> findByReporterIdOrderByCreatedAtDescIdDesc(Long reporterId, Pageable pageable);
}
