package org.example.backend.transaction.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.transaction.config.DecisionProperties;
import org.example.backend.transaction.enums.TransactionStatus;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DecisionService implements IDecisionService {

    private final DecisionProperties props;

    @Override
    public TransactionStatus decide(double score) {
        if (score > props.blockThreshold()) {
            return TransactionStatus.BLOCKED;
        }
        if (score >= props.reviewThreshold()) {
            return TransactionStatus.PENDING_REVIEW;
        }
        return TransactionStatus.APPROVED;
    }
}