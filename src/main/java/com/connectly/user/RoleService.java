package com.connectly.user;

import com.connectly.common.AuditLog;
import com.connectly.common.BadRequestException;
import com.connectly.common.ForbiddenException;
import com.connectly.common.NotFoundException;
import com.connectly.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Promotions and demotions. Only admins can do it, and never to themselves. */
@Service
@RequiredArgsConstructor
public class RoleService {

    private final UserRepository userRepository;

    @Transactional
    public UserResponse changeRole(AuthenticatedUser actor, Long targetId, Role newRole) {
        if (actor.role() != Role.ADMIN) {
            throw new ForbiddenException("Only admins can change roles");
        }
        // An admin cannot demote themselves, so there is always at least one admin left.
        if (actor.id().equals(targetId)) {
            throw new BadRequestException("You cannot change your own role");
        }
        User target = userRepository.findById(targetId).orElseThrow(() -> new NotFoundException("User not found"));
        AuditLog.info("ROLE_CHANGED", "actor", actor.id(), "target", targetId, "from", target.getRole(), "to", newRole);
        target.setRole(newRole);
        return UserResponse.from(target);
    }
}
