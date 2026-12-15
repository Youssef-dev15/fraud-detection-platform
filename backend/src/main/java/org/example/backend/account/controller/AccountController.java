package org.example.backend.account.controller;

import lombok.RequiredArgsConstructor;
import org.example.backend.account.dto.AccountResponse;
import org.example.backend.account.service.AccountService;
import org.example.backend.account.service.IAccountService;
import org.example.backend.auth.Security.CurrentUserProvider;
import org.example.backend.common.DTO.PageResponse;
import org.example.backend.user.dto.UserResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final IAccountService accountService;
    private final CurrentUserProvider currentUser;

    @GetMapping("/me")
    public AccountResponse me() {
        return accountService.getByUserId(currentUser.getCurrentUserId());
    }
}