package org.example.backend.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;
@ConfigurationProperties(prefix = "scoring")
public record ScoringProperties (
        String baseUrl,
        String apiKey,
        Duration connectTimeout,
        Duration readTimeout
)  {
}
