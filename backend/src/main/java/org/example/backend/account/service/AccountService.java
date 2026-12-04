package org.example.backend.account.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.account.dto.AccountResponse;
import org.example.backend.account.repository.AccountRepository;
import org.example.backend.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountService implements IAccountService {

    private final AccountRepository accountRepository;

    @Override
    public AccountResponse getByUserId(UUID userId) {
        return accountRepository.findByUserId(userId)
                .map(AccountResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
    }
}