package org.example.backend.account.dto;
import org.example.backend.account.enums.AccountStatus;
import org.example.backend.account.model.Account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

// account/dto
public record AccountResponse(
        UUID id, String accountNumber, BigDecimal balance,
        String currency, AccountStatus status, Instant createdAt
) {
    public static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getAccountNumber(),
                account.getBalance(), account.getCurrency(),
                account.getStatus(), account.getCreatedAt());
    }
}