package org.example.backend.transaction.service;

import org.example.backend.transaction.enums.TransactionStatus;

public interface IDecisionService {
    TransactionStatus decide(double score);
}