package org.example.backend.auth.service;

import org.example.backend.auth.Security.JwtConfig;
import org.example.backend.auth.Security.JwtProperties;
import org.example.backend.user.enums.Role;
import org.example.backend.user.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
class JwtServiceTest {

    private final JwtProperties props =
            new JwtProperties("test-secret-test-secret-test-secret-123", Duration.ofMinutes(30));
    private final JwtConfig config = new JwtConfig();
    private final JwtDecoder decoder = config.jwtDecoder(props);

    private JwtService serviceAt(Instant now) {
        return new JwtService(config.jwtEncoder(props),
                props,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    private User user() {
        return User.builder().id(UUID.randomUUID()).role(Role.CLIENT).build();
    }

    @Test
    void tokenContainsUserIdAndRole() {
        User user = user();
        String token = serviceAt(Instant.now()).generateToken(user);

        Jwt jwt = decoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("CLIENT");
    }

    @Test
    void expiredTokenIsRejected() {
        // Token created in 2020 is long expired for the decoder (system clock)
        String token = serviceAt(Instant.parse("2020-01-01T00:00:00Z")).generateToken(user());

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = serviceAt(Instant.now()).generateToken(user());
        String[] parts = token.split("\\.");
        char original = parts[1].charAt(10);
        char changed = original == 'A' ? 'B' : 'A';
        String tamperedPayload = parts[1].substring(0, 10) + changed + parts[1].substring(11);
        String tampered = parts[0] + "." + tamperedPayload + "." + parts[2];

        assertThatThrownBy(() -> decoder.decode(tampered)).isInstanceOf(JwtException.class);
    }
}