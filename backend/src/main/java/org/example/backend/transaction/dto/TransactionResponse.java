package org.example.backend.transaction.dto;

import org.example.backend.transaction.enums.TransactionStatus;
import org.example.backend.transaction.enums.TransactionType;
import org.example.backend.transaction.model.Transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        TransactionType type,
        BigDecimal amount,
        String currency,
        TransactionStatus status,
        String originAccountNumber,
        String destinationAccountNumber,
        Instant createdAt,
        Instant decidedAt
) {
    public static TransactionResponse from(Transaction t) {
        return new TransactionResponse(
                t.getId(), t.getType(), t.getAmount(), t.getCurrency(), t.getStatus(),
                t.getOriginAccount().getAccountNumber(),
                t.getDestAccount() == null ? null : t.getDestAccount().getAccountNumber(),
                t.getCreatedAt(), t.getDecidedAt());
    }
}