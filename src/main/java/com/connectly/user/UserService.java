package com.connectly.user;

import com.connectly.auth.RefreshTokenService;
import com.connectly.common.BadRequestException;
import com.connectly.common.ConflictException;
import com.connectly.common.NotFoundException;
import com.connectly.location.LocationService;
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

    @Transactional(readOnly = true)
    public UserResponse getMe(Long userId) {
        return UserResponse.from(find(userId));
    }

    @Transactional(readOnly = true)
    public PublicUserResponse getPublicProfile(Long userId) {
        User user = find(userId);
        UserLocation location = locationRepository.findByUserId(userId).orElse(null);
        return new PublicUserResponse(
                user.getId(),
                user.getUsername(),
                user.getFirstName(),
                user.getProfileImageUrl(),
                user.getRole(),
                user.getRegisteredAt(),
                locationService.publicLocationOf(location));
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
        user.setProfileImageUrl(imageStorage.store(userId, image, user.getProfileImageUrl()));
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse removeProfileImage(Long userId) {
        User user = find(userId);
        if (user.getProfileImageUrl() != null) {
            imageStorage.delete(userId, user.getProfileImageUrl());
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
