package org.example.backend.auth.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.auth.DTO.LoginRequest;
import org.example.backend.auth.DTO.LoginResponse;
import org.example.backend.auth.Security.JwtProperties;
import org.example.backend.common.exception.BusinessRuleException;
import org.example.backend.user.enums.UserStatus;
import org.example.backend.user.model.User;
import org.example.backend.user.repository.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
@Service
@RequiredArgsConstructor
public class AuthService implements IAuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final IJwtService jwtService;
    private final JwtProperties jwtProperties;

    @Override
    public LoginResponse login(LoginRequest request) {
        // Same error for "unknown email" and "wrong password": no account enumeration
        User user = userRepository.findByEmail(request.email().trim().toLowerCase())
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        // Status is checked only AFTER the password is proven correct
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            throw new BusinessRuleException("Email not verified");
        }
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new BusinessRuleException("Account suspended");
        }

        String token = jwtService.generateToken(user);
        return new LoginResponse(token, "Bearer",
                jwtProperties.expiration().toSeconds(), user.getRole().name());
    }
}
