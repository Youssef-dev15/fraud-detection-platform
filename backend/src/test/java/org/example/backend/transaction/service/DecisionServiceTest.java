package org.example.backend.transaction.service;

import org.example.backend.transaction.config.DecisionProperties;
import org.example.backend.transaction.enums.TransactionStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;

class DecisionServiceTest {

    private final DecisionService service =
            new DecisionService(new DecisionProperties(0.40, 0.75));

    @ParameterizedTest
    @CsvSource({
            "0.0,    APPROVED",
            "0.3999, APPROVED",
            "0.40,   PENDING_REVIEW",
            "0.60,   PENDING_REVIEW",
            "0.75,   PENDING_REVIEW",
            "0.7501, BLOCKED",
            "1.0,    BLOCKED"
    })
    void decidesFromScore(double score, TransactionStatus expected) {
        assertThat(service.decide(score)).isEqualTo(expected);
    }

    @Test
    void rejectsInconsistentThresholds() {
        assertThatThrownBy(() -> new DecisionProperties(0.80, 0.50))
                .isInstanceOf(IllegalArgumentException.class);
    }
}