package org.example.backend.transaction.service;

import org.example.backend.common.DTO.PageResponse;
import org.example.backend.transaction.dto.CreateTransactionRequest;
import org.example.backend.transaction.dto.TransactionResponse;

import java.util.UUID;

public interface ItransactionService {
    TransactionResponse create(UUID userId, CreateTransactionRequest request);
    PageResponse<TransactionResponse> history(UUID userId, int page, int size);
    TransactionResponse getById(UUID userId, UUID transactionId);
}
