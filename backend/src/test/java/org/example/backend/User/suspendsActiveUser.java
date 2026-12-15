package org.example.backend.User;

import org.example.backend.common.exception.BusinessRuleException;
import org.example.backend.common.exception.ResourceNotFoundException;
import org.example.backend.user.dto.UserResponse;
import org.example.backend.user.enums.Role;
import org.example.backend.user.enums.UserStatus;
import org.example.backend.user.model.User;
import org.example.backend.user.repository.UserRepository;
import org.example.backend.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    UserRepository userRepository;
    @InjectMocks
    UserService service;

    private User user(UserStatus status) {
        return User.builder().id(UUID.randomUUID()).email("a@demo.tn").fullName("A")
                .role(Role.CLIENT).status(status).build();
    }

    @Test
    void suspendsActiveUser() {
        User target = user(UserStatus.ACTIVE);
        when(userRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(userRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        UserResponse response = service.changeStatus(UUID.randomUUID(), target.getId(), UserStatus.SUSPENDED);

        assertThat(response.status()).isEqualTo(UserStatus.SUSPENDED);
    }

    @Test
    void adminCannotChangeOwnStatus() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> service.changeStatus(id, id, UserStatus.SUSPENDED))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsPendingVerificationAsTargetStatus() {
        assertThatThrownBy(() -> service.changeStatus(UUID.randomUUID(), UUID.randomUUID(),
                UserStatus.PENDING_VERIFICATION))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void cannotActivateUserWhoNeverVerifiedEmail() {
        User target = user(UserStatus.PENDING_VERIFICATION);
        when(userRepository.findById(target.getId())).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> service.changeStatus(UUID.randomUUID(), target.getId(), UserStatus.ACTIVE))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void unknownUserThrowsNotFound() {
        UUID id = UUID.randomUUID();
        when(userRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(id)).isInstanceOf(ResourceNotFoundException.class);
    }
}