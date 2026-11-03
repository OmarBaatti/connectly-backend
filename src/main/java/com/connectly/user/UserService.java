package com.connectly.user;

import com.connectly.auth.RefreshTokenService;
import com.connectly.common.BadRequestException;
import com.connectly.common.ConflictException;
import com.connectly.common.NotFoundException;
import com.connectly.location.LocationService;
import com.connectly.presence.PresenceService;
import com.connectly.social.FriendshipRepository;
import com.connectly.social.FriendshipStatus;
import com.connectly.social.Relationship;
import com.connectly.storage.ImageKind;
import com.connectly.storage.ImageStorage;
import com.connectly.storage.ImageValidator;
import com.connectly.storage.ValidatedImage;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final UserLocationRepository locationRepository;
    private final PasswordEncoder passwordEncoder;
    private final ImageValidator imageValidator;
    private final ImageStorage imageStorage;
    private final LocationService locationService;
    private final RefreshTokenService refreshTokens;
    private final PresenceService presence;
    private final FriendshipRepository friendshipRepository;
    private final com.connectly.interest.InterestService interestService;
    private final com.connectly.chat.MessagePolicy messagePolicy;

    @Transactional(readOnly = true)
    public UserResponse getMe(Long userId) {
        return UserResponse.from(find(userId));
    }

    /** A profile as {@code viewerId} may see it: location trimmed to its privacy mode, online only if shared. */
    @Transactional(readOnly = true)
    public PublicUserResponse getPublicProfile(Long viewerId, Long userId) {
        User user = find(userId);
        if (user.getDeletedAt() != null) {
            throw new NotFoundException("User not found");
        }
        UserLocation location = locationRepository.findByUserId(userId).orElse(null);
        return new PublicUserResponse(
                user.getId(),
                user.getUsername(),
                user.getFirstName(),
                user.getProfileImageUrl(),
                user.getRole(),
                user.getRegisteredAt(),
                locationService.publicLocationOf(location),
                user.isShowOnline() && presence.isOnline(userId),
                relationshipOf(viewerId, userId),
                !viewerId.equals(userId) && messagePolicy.allows(viewerId, user),
                interestService.of(userId));
    }

    private Relationship relationshipOf(Long viewerId, Long otherId) {
        if (viewerId.equals(otherId)) {
            return Relationship.NONE;
        }
        return friendshipRepository.findBetween(viewerId, otherId).map(friendship -> {
            if (friendship.getStatus() == FriendshipStatus.ACCEPTED) {
                return Relationship.FRIENDS;
            }
            return friendship.getRequester().getId().equals(viewerId) ? Relationship.REQUEST_SENT : Relationship.REQUEST_RECEIVED;
        }).orElse(Relationship.NONE);
    }

    @Transactional(readOnly = true)
    public PrivacyResponse getPrivacy(Long userId) {
        return PrivacyResponse.from(find(userId));
    }

    @Transactional
    public PrivacyResponse updatePrivacy(Long userId, UpdatePrivacyRequest request) {
        User user = find(userId);
        if (request.listed() != null) {
            user.setListed(request.listed());
        }
        if (request.showOnline() != null) {
            user.setShowOnline(request.showOnline());
        }
        if (request.allowStrangerMessages() != null) {
            user.setAllowStrangerMessages(request.allowStrangerMessages());
        }
        return PrivacyResponse.from(user);
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = find(userId);
        if (request.username() != null && !request.username().equalsIgnoreCase(user.getUsername())) {
            if (userRepository.existsByUsernameIgnoreCase(request.username())) {
                throw new ConflictException("Username already taken");
            }
            user.setUsername(request.username());
        } else if (request.username() != null) {
            user.setUsername(request.username());
        }
        if (request.firstName() != null) {
            user.setFirstName(requireText(request.firstName(), "firstName"));
        }
        if (request.lastName() != null) {
            user.setLastName(requireText(request.lastName(), "lastName"));
        }
        return UserResponse.from(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = find(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        // Anyone holding an old refresh token (a stolen cookie, a forgotten device) is logged out.
        refreshTokens.revokeAll(userId);
    }

    @Transactional
    public UserResponse uploadProfileImage(Long userId, MultipartFile file) {
        User user = find(userId);
        ValidatedImage image = imageValidator.validate(file);
        user.setProfileImageUrl(imageStorage.store(ImageKind.PROFILE, userId, image, user.getProfileImageUrl()));
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse removeProfileImage(Long userId) {
        User user = find(userId);
        if (user.getProfileImageUrl() != null) {
            imageStorage.delete(ImageKind.PROFILE, userId, user.getProfileImageUrl());
            user.setProfileImageUrl(null);
        }
        return UserResponse.from(user);
    }

    private User find(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
    }

    private String requireText(String value, String field) {
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException(field + " must not be blank");
        }
        return trimmed;
    }
}
