package com.connectly.moderation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MessageReportRepository extends JpaRepository<MessageReport, Long> {

    boolean existsByMessageIdAndReporterIdAndStatus(Long messageId, Long reporterId, ReportStatus status);

    Page<MessageReport> findByReporterIdOrderByCreatedAtDescIdDesc(Long reporterId, Pageable pageable);

    List<MessageReport> findByMessageIdAndStatus(Long messageId, ReportStatus status);

    /** The work queue: oldest first, so nothing waits forever. */
    @Query(value = """
            select r from MessageReport r
            join fetch r.message m join fetch m.sender join fetch r.reporter left join fetch r.handledBy
            where r.status = :status
            order by r.createdAt asc, r.id asc""",
            countQuery = "select count(r) from MessageReport r where r.status = :status")
    Page<MessageReport> findQueue(@Param("status") ReportStatus status, Pageable pageable);

    /** Closed reports: most recently handled first. */
    @Query(value = """
            select r from MessageReport r
            join fetch r.message m join fetch m.sender join fetch r.reporter left join fetch r.handledBy
            where r.status = :status
            order by r.handledAt desc, r.id desc""",
            countQuery = "select count(r) from MessageReport r where r.status = :status")
    Page<MessageReport> findClosed(@Param("status") ReportStatus status, Pageable pageable);

    @Query("""
            select r from MessageReport r
            join fetch r.message m join fetch m.sender join fetch r.reporter left join fetch r.handledBy
            where r.id = :id""")
    Optional<MessageReport> findDetail(@Param("id") Long id);

    /** How many reports (in any state) each message has received. */
    @Query("select r.message.id as messageId, count(r) as total from MessageReport r where r.message.id in :ids group by r.message.id")
    List<ReportCount> countByMessage(@Param("ids") Collection<Long> ids);

    interface ReportCount {
        Long getMessageId();

        Long getTotal();
    }
}
