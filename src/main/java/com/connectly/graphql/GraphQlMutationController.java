package com.connectly.graphql;

import com.connectly.chat.MessageContentRequest;
import com.connectly.chat.MessageResponse;
import com.connectly.chat.MessageService;
import com.connectly.chat.ReactionCount;
import com.connectly.chat.ReactionService;
import com.connectly.common.BadRequestException;
import com.connectly.ratelimit.UserRateLimits;
import com.connectly.security.AuthenticatedUser;
import com.connectly.user.UpdateProfileRequest;
import com.connectly.user.UserResponse;
import com.connectly.user.UserService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The write side. Input is validated with the same Bean Validation annotations as the REST
 * request bodies, and the chat limits that the HTTP filter applies to REST are applied here by
 * hand because the filter cannot look inside a GraphQL request.
 */
@Controller
@RequiredArgsConstructor
public class GraphQlMutationController {

    static final int MAX_BATCH = 10;

    private final MessageService messageService;
    private final ReactionService reactionService;
    private final UserService userService;
    private final UserRateLimits rateLimits;
    private final Validator validator;

    @MutationMapping
    public MessageResponse postMessage(@Argument PostMessageInput input, @AuthenticationPrincipal AuthenticatedUser me) {
        validate(input);
        rateLimits.enforce("room-message", me.id());
        return messageService.post(me.id(), input.roomId(), input.content());
    }

    /** One by one, not atomic: if the fourth fails, the first three stay posted. */
    @MutationMapping
    public List<MessageResponse> postMessages(@Argument List<PostMessageInput> input,
                                              @AuthenticationPrincipal AuthenticatedUser me) {
        if (input.isEmpty() || input.size() > MAX_BATCH) {
            throw new BadRequestException("input must contain between 1 and " + MAX_BATCH + " messages");
        }
        input.forEach(this::validate);
        List<MessageResponse> posted = new ArrayList<>();
        for (PostMessageInput message : input) {
            rateLimits.enforce("room-message", me.id());
            posted.add(messageService.post(me.id(), message.roomId(), message.content()));
        }
        return posted;
    }

    @MutationMapping
    public MessageResponse editMessage(@Argument Long roomId, @Argument Long messageId, @Argument String content,
                                       @AuthenticationPrincipal AuthenticatedUser me) {
        validate(new MessageContentRequest(content));
        return messageService.edit(me.id(), roomId, messageId, content);
    }

    @MutationMapping
    public Long deleteMessage(@Argument Long roomId, @Argument Long messageId,
                              @AuthenticationPrincipal AuthenticatedUser me) {
        messageService.delete(me, roomId, messageId);
        return messageId;
    }

    @MutationMapping
    public List<ReactionCount> reactToMessage(@Argument Long roomId, @Argument Long messageId, @Argument String emoji,
                                              @AuthenticationPrincipal AuthenticatedUser me) {
        rateLimits.enforce("room-reaction", me.id());
        return reactionService.addToRoomMessage(me.id(), roomId, messageId, emoji);
    }

    @MutationMapping
    public List<ReactionCount> removeReaction(@Argument Long roomId, @Argument Long messageId, @Argument String emoji,
                                              @AuthenticationPrincipal AuthenticatedUser me) {
        return reactionService.removeFromRoomMessage(me.id(), roomId, messageId, emoji);
    }

    @MutationMapping
    public UserResponse updateProfile(@Argument UpdateProfileRequest input, @AuthenticationPrincipal AuthenticatedUser me) {
        validate(input);
        return userService.updateProfile(me.id(), input);
    }

    private void validate(Object input) {
        Set<ConstraintViolation<Object>> violations = validator.validate(input);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
    }
}
