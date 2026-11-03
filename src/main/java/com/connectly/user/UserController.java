package com.connectly.user;

import com.connectly.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return userService.getMe(principal.id());
    }

    @PatchMapping("/me")
    public UserResponse updateProfile(@AuthenticationPrincipal AuthenticatedUser principal,
                                      @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(principal.id(), request);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AuthenticatedUser principal,
                               @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(principal.id(), request);
    }

    @PostMapping(value = "/me/profile-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UserResponse uploadProfileImage(@AuthenticationPrincipal AuthenticatedUser principal,
                                           @RequestPart("file") MultipartFile file) {
        return userService.uploadProfileImage(principal.id(), file);
    }

    @DeleteMapping("/me/profile-image")
    public UserResponse removeProfileImage(@AuthenticationPrincipal AuthenticatedUser principal) {
        return userService.removeProfileImage(principal.id());
    }

    @GetMapping("/me/privacy")
    public PrivacyResponse privacy(@AuthenticationPrincipal AuthenticatedUser principal) {
        return userService.getPrivacy(principal.id());
    }

    @PutMapping("/me/privacy")
    public PrivacyResponse updatePrivacy(@AuthenticationPrincipal AuthenticatedUser principal,
                                         @Valid @RequestBody UpdatePrivacyRequest request) {
        return userService.updatePrivacy(principal.id(), request);
    }

    @GetMapping("/{id}")
    public PublicUserResponse profile(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
        return userService.getPublicProfile(principal.id(), id);
    }
}
