package org.example.backend.auth.Security;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String secret, Duration expiration) {
    @Override
    public String toString() {
        return "JwtProperties[expiration=" + expiration + "]";
    }
}