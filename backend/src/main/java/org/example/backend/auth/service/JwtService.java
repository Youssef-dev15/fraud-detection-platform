package org.example.backend.auth.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.auth.Security.JwtProperties;
import org.example.backend.user.model.User;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class JwtService implements IJwtService {

    private static final String ISSUER = "safeledger";

    private final JwtEncoder encoder;
    private final JwtProperties props;
    private final Clock clock;

    @Override
    public String generateToken(User user) {
        Instant now = Instant.now(clock);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.expiration()))
                .claim("role", user.getRole().name())
                .build();

        // The header MUST say HS256, otherwise Spring tries RS256 and fails
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}