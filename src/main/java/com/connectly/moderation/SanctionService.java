package com.connectly.moderation;

import com.connectly.common.AuditLog;
import com.connectly.common.ConflictException;
import com.connectly.common.NotFoundException;
import com.connectly.common.PageResponse;
import com.connectly.security.AuthenticatedUser;
import com.connectly.user.User;
import com.connectly.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Mutes (temporary, silence a person everywhere) and bans (block the account until lifted). */
@Service
@RequiredArgsConstructor
public class SanctionService {

    private final MuteRepository muteRepository;
    private final BanRepository banRepository;
    private final UserRepository userRepository;
    private final SanctionPolicy policy;

    @Transactional
    public MuteResponse mute(AuthenticatedUser actor, Long targetId, int durationMinutes, String reason) {
        User target = findTarget(actor, targetId);
        User moderator = userRepository.getReferenceById(actor.id());
        Mute mute = muteRepository.save(new Mute(target, moderator, clean(reason),
                Instant.now().plus(Duration.ofMinutes(durationMinutes))));
        AuditLog.info("MUTE", "actor", actor.id(), "target", targetId, "minutes", durationMinutes);
        return MuteResponse.from(mute);
    }

    /** Ends every active mute of the user. */
    @Transactional
    public void liftMute(AuthenticatedUser actor, Long targetId) {
        findTarget(actor, targetId);
        List<Mute> active = muteRepository.findByUserIdAndExpiresAtAfter(targetId, Instant.now());
        if (active.isEmpty()) {
            throw new NotFoundException("This user is not muted");
        }
        active.forEach(Mute::expireNow);
        AuditLog.info("MUTE_LIFTED", "actor", actor.id(), "target", targetId);
    }

    @Transactional(readOnly = true)
    public PageResponse<MuteResponse> mutes(boolean activeOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<Mute> result = activeOnly
                ? muteRepository.findByExpiresAtAfterOrderByCreatedAtDescIdDesc(Instant.now(), pageable)
                : muteRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
        return PageResponse.of(result.getContent().stream().map(MuteResponse::from).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional
    public BanResponse ban(AuthenticatedUser actor, Long targetId, String reason) {
        User target = findTarget(actor, targetId);
        if (banRepository.existsByUserIdAndLiftedAtIsNull(targetId)) {
            throw new ConflictException("This user is already banned");
        }
        User moderator = userRepository.getReferenceById(actor.id());
        BanResponse response = BanResponse.from(banRepository.save(new Ban(target, moderator, clean(reason))));
        AuditLog.info("BAN", "actor", actor.id(), "target", targetId);
        return response;
    }

    @Transactional
    public void unban(AuthenticatedUser actor, Long targetId) {
        findTarget(actor, targetId);
        List<Ban> active = banRepository.findByUserIdAndLiftedAtIsNull(targetId);
        if (active.isEmpty()) {
            throw new NotFoundException("This user is not banned");
        }
        Instant now = Instant.now();
        active.forEach(ban -> ban.setLiftedAt(now));
        AuditLog.info("BAN_LIFTED", "actor", actor.id(), "target", targetId);
    }

    @Transactional(readOnly = true)
    public PageResponse<BanResponse> bans(boolean activeOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<Ban> result = activeOnly
                ? banRepository.findByLiftedAtIsNullOrderByCreatedAtDescIdDesc(pageable)
                : banRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
        return PageResponse.of(result.getContent().stream().map(BanResponse::from).toList(),
                page, size, result.getTotalElements());
    }

    private User findTarget(AuthenticatedUser actor, Long targetId) {
        User target = userRepository.findById(targetId).orElseThrow(() -> new NotFoundException("User not found"));
        policy.ensureAllowed(actor.id(), actor.role(), target);
        return target;
    }

    private String clean(String reason) {
        return reason == null || reason.isBlank() ? null : reason.trim();
    }
}
