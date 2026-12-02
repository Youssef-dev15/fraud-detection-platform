package org.example.backend.scoring.dto;

import java.math.BigDecimal;
public record ScoringRequest(
        String type,
        BigDecimal amount,
        BigDecimal oldbalanceOrg,
        BigDecimal oldbalanceDest
) {}