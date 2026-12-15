package org.example.backend.account.controller;

import lombok.RequiredArgsConstructor;
import org.example.backend.account.dto.AdminAccountResponse;
import org.example.backend.account.service.IAccountService;
import org.example.backend.common.DTO.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/accounts")
@RequiredArgsConstructor
public class AdminAccountController {

    private final IAccountService accountService;

    @GetMapping
    public PageResponse<AdminAccountResponse> list(@RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return accountService.listAll(page, size);
    }
}