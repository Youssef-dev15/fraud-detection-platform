package org.example.backend.auth.service;

import org.example.backend.auth.DTO.LoginRequest;
import org.example.backend.auth.DTO.LoginResponse;
import org.example.backend.auth.Security.JwtProperties;
import org.example.backend.common.exception.BusinessRuleException;
import org.example.backend.user.enums.Role;
import org.example.backend.user.enums.UserStatus;
import org.example.backend.user.model.User;
import org.example.backend.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    UserRepository userRepository;
    @Mock IJwtService jwtService;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private final JwtProperties props =
            new JwtProperties("x".repeat(32), Duration.ofMinutes(30));
    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, encoder, jwtService, props);
    }

    private User user(UserStatus status) {
        return User.builder().id(UUID.randomUUID()).email("a@demo.tn")
                .passwordHash(encoder.encode("Demo@1234"))
                .role(Role.CLIENT).status(status).build();
    }

    private LoginRequest request(String password) {
        return new LoginRequest("a@demo.tn", password);
    }

    @Test
    void returnsTokenForValidCredentials() {
        when(userRepository.findByEmail("a@demo.tn")).thenReturn(Optional.of(user(UserStatus.ACTIVE)));
        when(jwtService.generateToken(any())).thenReturn("token");

        LoginResponse response = service.login(request("Demo@1234"));

        assertThat(response.accessToken()).isEqualTo("token");
        assertThat(response.expiresIn()).isEqualTo(1800);
        assertThat(response.role()).isEqualTo("CLIENT");
    }

    @Test
    void rejectsWrongPassword() {
        when(userRepository.findByEmail("a@demo.tn")).thenReturn(Optional.of(user(UserStatus.ACTIVE)));

        assertThatThrownBy(() -> service.login(request("wrong")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void rejectsUnknownEmailWithSameError() {
        when(userRepository.findByEmail("a@demo.tn")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(request("Demo@1234")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void rejectsUnverifiedEmail() {
        when(userRepository.findByEmail("a@demo.tn"))
                .thenReturn(Optional.of(user(UserStatus.PENDING_VERIFICATION)));

        assertThatThrownBy(() -> service.login(request("Demo@1234")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsSuspendedAccount() {
        when(userRepository.findByEmail("a@demo.tn"))
                .thenReturn(Optional.of(user(UserStatus.SUSPENDED)));

        assertThatThrownBy(() -> service.login(request("Demo@1234")))
                .isInstanceOf(BusinessRuleException.class);
    }
}