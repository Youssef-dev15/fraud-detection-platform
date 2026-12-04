package org.example.backend.user.controller;

import lombok.RequiredArgsConstructor;
import org.example.backend.auth.Security.CurrentUserProvider;
import org.example.backend.user.dto.UserResponse;
import org.example.backend.user.service.IUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final IUserService userService;
    private final CurrentUserProvider currentUser;

    @GetMapping("/me")
    public UserResponse me() {
        return userService.getById(currentUser.getCurrentUserId());
    }
}