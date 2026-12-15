package org.example.backend.transaction.event;

import org.example.backend.transaction.enums.TransactionStatus;

import java.util.UUID;

// Published after each created transaction; notifications and convocations will listen (blocks 4 and 5)
public record TransactionCreatedEvent(UUID transactionId, UUID userId, TransactionStatus status) {}