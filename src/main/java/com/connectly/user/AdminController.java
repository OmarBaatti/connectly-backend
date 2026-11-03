package com.connectly.user;

import com.connectly.common.PlainText;
import com.connectly.chat.CategoryResponse;
import com.connectly.chat.CategoryService;
import com.connectly.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Admin-only actions; everything under {@code /api/admin} requires the ADMIN role (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    public record RoleRequest(@NotNull Role role) {
    }

    public record CategoryRequest(
            @NotBlank @Size(min = 2, max = 50) @PlainText String name,
            @Size(max = 255) @PlainText String description) {
    }

    private final RoleService roleService;
    private final CategoryService categoryService;

    @PatchMapping("/users/{userId}/role")
    public UserResponse changeRole(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable Long userId,
                                   @Valid @RequestBody RoleRequest request) {
        return roleService.changeRole(actor, userId, request.role());
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse createCategory(@Valid @RequestBody CategoryRequest request) {
        return categoryService.create(request.name(), request.description());
    }

    @PutMapping("/categories/{id}")
    public CategoryResponse updateCategory(@PathVariable Long id, @Valid @RequestBody CategoryRequest request) {
        return categoryService.update(id, request.name(), request.description());
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id) {
        categoryService.delete(id);
    }
}
