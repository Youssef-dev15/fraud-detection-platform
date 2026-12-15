package org.example.backend.transaction.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.example.backend.transaction.enums.TransactionType;

import java.math.BigDecimal;

public record CreateTransactionRequest(
        @NotNull TransactionType type,
        @NotNull @Positive @Digits(integer = 12, fraction = 3) BigDecimal amount,
        @Size(max = 20) String destinationAccountNumber // required only for TRANSFER
) {}