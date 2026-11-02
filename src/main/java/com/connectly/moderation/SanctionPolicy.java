package com.connectly.moderation;

import com.connectly.common.BadRequestException;
import com.connectly.common.ForbiddenException;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.springframework.stereotype.Component;

/**
 * Who may sanction whom: nobody sanctions themselves, and you can only sanction someone who
 * ranks strictly below you (moderators handle users, admins handle users and moderators, and
 * nobody sanctions an admin). This stops a moderator from muting or banning their colleagues
 * or their boss.
 */
@Component
public class SanctionPolicy {

    public void ensureAllowed(Long actorId, Role actorRole, User target) {
        if (target.getId().equals(actorId)) {
            throw new BadRequestException("You cannot sanction yourself");
        }
        if (rank(actorRole) <= rank(target.getRole())) {
            throw new ForbiddenException("You cannot sanction a user with the same or a higher role");
        }
    }

    private int rank(Role role) {
        return switch (role) {
            case USER -> 0;
            case MODERATOR -> 1;
            case ADMIN -> 2;
        };
    }
}
