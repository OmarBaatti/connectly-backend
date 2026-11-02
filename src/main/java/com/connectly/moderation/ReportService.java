package com.connectly.moderation;

import com.connectly.chat.ConversationAccess;
import com.connectly.chat.DirectMessage;
import com.connectly.chat.DirectMessageRepository;
import com.connectly.chat.Message;
import com.connectly.chat.RoomMessageRepository;
import com.connectly.common.BadRequestException;
import com.connectly.common.ConflictException;
import com.connectly.common.NotFoundException;
import com.connectly.common.PageResponse;
import com.connectly.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * How users flag a message to moderators. A reported private message is the only way a
 * moderator ever sees the content of a conversation.
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final MessageReportRepository reportRepository;
    private final RoomMessageRepository roomMessageRepository;
    private final DirectMessageRepository directMessageRepository;
    private final ConversationAccess conversationAccess;
    private final UserRepository userRepository;

    @Transactional
    public ReportResponse reportRoomMessage(Long reporterId, Long roomId, Long messageId, String reason) {
        Message message = roomMessageRepository.findActive(messageId, roomId)
                .orElseThrow(() -> new NotFoundException("Message not found"));
        return create(reporterId, message, reason);
    }

    @Transactional
    public ReportResponse reportDirectMessage(Long reporterId, Long conversationId, Long messageId, String reason) {
        conversationAccess.require(reporterId, conversationId);
        DirectMessage message = directMessageRepository.findActive(messageId, conversationId)
                .orElseThrow(() -> new NotFoundException("Message not found"));
        return create(reporterId, message, reason);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportResponse> mine(Long reporterId, int page, int size) {
        Page<MessageReport> result = reportRepository
                .findByReporterIdOrderByCreatedAtDescIdDesc(reporterId, PageRequest.of(page, size));
        return PageResponse.of(result.getContent().stream().map(ReportResponse::from).toList(),
                page, size, result.getTotalElements());
    }

    private ReportResponse create(Long reporterId, Message message, String reason) {
        if (message.getSender().getId().equals(reporterId)) {
            throw new BadRequestException("You cannot report your own message");
        }
        if (reportRepository.existsByMessageIdAndReporterIdAndStatus(message.getId(), reporterId, ReportStatus.OPEN)) {
            throw new ConflictException("You already reported this message");
        }
        MessageReport report = new MessageReport(message, userRepository.getReferenceById(reporterId), reason.trim());
        return ReportResponse.from(reportRepository.save(report));
    }
}
