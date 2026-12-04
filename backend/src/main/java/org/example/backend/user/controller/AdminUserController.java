package org.example.backend.user.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.backend.auth.Security.CurrentUserProvider;
import org.example.backend.common.DTO.PageResponse;
import org.example.backend.user.dto.UpdateUserStatusRequest;
import org.example.backend.user.dto.UserResponse;
import org.example.backend.user.service.IUserService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final IUserService userService;
    private final CurrentUserProvider currentUser;

    @GetMapping
    public PageResponse<UserResponse> list(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return userService.list(page, size);
    }

    @PatchMapping("/{id}/status")
    public UserResponse changeStatus(@PathVariable UUID id,
                                     @Valid @RequestBody UpdateUserStatusRequest request) {
        return userService.changeStatus(currentUser.getCurrentUserId(), id, request.status());
    }
}