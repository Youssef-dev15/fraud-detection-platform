package org.example.backend.transaction.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "decision")
public record DecisionProperties(double reviewThreshold, double blockThreshold) {
    public DecisionProperties {
        if (reviewThreshold < 0 || blockThreshold > 1 || reviewThreshold >= blockThreshold) {
            throw new IllegalArgumentException(
                    "decision thresholds must satisfy 0 <= review < block <= 1");
        }
    }
}