package org.example.backend.account.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.account.dto.AccountResponse;
import org.example.backend.account.dto.AdminAccountResponse;
import org.example.backend.account.repository.AccountRepository;
import org.example.backend.common.DTO.PageResponse;
import org.example.backend.common.exception.ResourceNotFoundException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminAccountResponse> listAll(int page, int size) {
        // Sort is fixed on the server: clients must not choose the sorted column
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(accountRepository.findAll(pageable).map(AdminAccountResponse::from));
    }
}