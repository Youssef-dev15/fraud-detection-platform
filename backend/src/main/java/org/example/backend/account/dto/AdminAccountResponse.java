package org.example.backend.account.dto;

import org.example.backend.account.enums.AccountStatus;
import org.example.backend.account.model.Account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminAccountResponse(
        UUID id,
        String accountNumber,
        BigDecimal balance,
        String currency,
        AccountStatus status,
        Instant createdAt,
        UUID ownerId,
        String ownerEmail,
        String ownerFullName
) {
    public static AdminAccountResponse from(Account a) {
        return new AdminAccountResponse(a.getId(), a.getAccountNumber(), a.getBalance(),
                a.getCurrency(), a.getStatus(), a.getCreatedAt(),
                a.getUser().getId(), a.getUser().getEmail(), a.getUser().getFullName());
    }
}