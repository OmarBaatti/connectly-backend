package com.connectly.moderation;

import com.connectly.common.AuditLog;
import com.connectly.chat.DirectMessage;
import com.connectly.chat.Message;
import com.connectly.chat.RoomMessage;
import com.connectly.common.ConflictException;
import com.connectly.common.NotFoundException;
import com.connectly.common.PageResponse;
import com.connectly.moderation.ReportDetailResponse.Kind;
import com.connectly.moderation.ReportDetailResponse.ReportedMessage;
import com.connectly.security.AuthenticatedUser;
import com.connectly.user.User;
import com.connectly.user.UserRepository;
import com.connectly.user.UserSummary;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The moderators' side of reports: a queue to work through, then resolve or dismiss. */
@Service
@RequiredArgsConstructor
public class ReportModerationService {

    private final MessageReportRepository reportRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PageResponse<ReportDetailResponse> list(ReportStatus status, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<MessageReport> result = status == ReportStatus.OPEN
                ? reportRepository.findQueue(status, pageable)
                : reportRepository.findClosed(status, pageable);
        Map<Long, Long> counts = countsFor(result.getContent());
        return PageResponse.of(result.getContent().stream().map(r -> toDetail(r, counts)).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ReportDetailResponse get(Long reportId) {
        MessageReport report = find(reportId);
        return toDetail(report, countsFor(List.of(report)));
    }

    /**
     * Closes the report as handled. With {@code deleteMessage} the message is removed too, and
     * the other open reports about it are closed with it, since they are moot.
     */
    @Transactional
    public ReportDetailResponse resolve(AuthenticatedUser actor, Long reportId, boolean deleteMessage) {
        MessageReport report = findOpen(reportId);
        User handler = userRepository.getReferenceById(actor.id());
        close(report, ReportStatus.RESOLVED, handler);
        AuditLog.info("REPORT_RESOLVED", "actor", actor.id(), "report", reportId, "deletedMessage", deleteMessage);
        if (deleteMessage) {
            report.getMessage().setDeleted(true);
            reportRepository.findByMessageIdAndStatus(report.getMessage().getId(), ReportStatus.OPEN)
                    .forEach(other -> close(other, ReportStatus.RESOLVED, handler));
        }
        return toDetail(report, countsFor(List.of(report)));
    }

    /** Closes the report with no action: it was not a real problem. */
    @Transactional
    public ReportDetailResponse dismiss(AuthenticatedUser actor, Long reportId) {
        MessageReport report = findOpen(reportId);
        close(report, ReportStatus.DISMISSED, userRepository.getReferenceById(actor.id()));
        AuditLog.info("REPORT_DISMISSED", "actor", actor.id(), "report", reportId);
        return toDetail(report, countsFor(List.of(report)));
    }

    private void close(MessageReport report, ReportStatus status, User handler) {
        report.setStatus(status);
        report.setHandledBy(handler);
        report.setHandledAt(Instant.now());
    }

    private MessageReport find(Long reportId) {
        return reportRepository.findDetail(reportId).orElseThrow(() -> new NotFoundException("Report not found"));
    }

    private MessageReport findOpen(Long reportId) {
        MessageReport report = find(reportId);
        if (report.getStatus() != ReportStatus.OPEN) {
            throw new ConflictException("This report is already closed");
        }
        return report;
    }

    private Map<Long, Long> countsFor(Collection<MessageReport> reports) {
        List<Long> messageIds = reports.stream().map(r -> r.getMessage().getId()).distinct().toList();
        Map<Long, Long> counts = new HashMap<>();
        if (!messageIds.isEmpty()) {
            reportRepository.countByMessage(messageIds).forEach(c -> counts.put(c.getMessageId(), c.getTotal()));
        }
        return counts;
    }

    private ReportDetailResponse toDetail(MessageReport report, Map<Long, Long> counts) {
        Message message = (Message) Hibernate.unproxy(report.getMessage());
        Kind kind = message instanceof DirectMessage ? Kind.DIRECT : Kind.ROOM;
        ReportedMessage reported = new ReportedMessage(
                message.getId(),
                kind,
                message instanceof RoomMessage room ? room.getRoom().getId() : null,
                message instanceof DirectMessage direct ? direct.getConversation().getId() : null,
                message.getContent(),
                message.getCreatedAt(),
                message.isDeleted(),
                UserSummary.from(message.getSender()));
        User handledBy = report.getHandledBy();
        return new ReportDetailResponse(
                report.getId(),
                report.getStatus(),
                report.getReason(),
                report.getCreatedAt(),
                UserSummary.from(report.getReporter()),
                reported,
                counts.getOrDefault(message.getId(), 1L),
                handledBy == null ? null : UserSummary.from(handledBy),
                report.getHandledAt());
    }
}
