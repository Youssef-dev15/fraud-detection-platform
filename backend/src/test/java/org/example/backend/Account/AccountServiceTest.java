package org.example.backend.Account;

import org.example.backend.account.dto.AccountResponse;
import org.example.backend.account.model.Account;
import org.example.backend.account.repository.AccountRepository;
import org.example.backend.account.service.AccountService;
import org.example.backend.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    AccountRepository accountRepository;
    @InjectMocks
    AccountService service;

    @Test
    void returnsAccountOfUser() {
        UUID userId = UUID.randomUUID();
        Account account = Account.builder().id(UUID.randomUUID()).accountNumber("TN0000000001")
                .balance(new BigDecimal("5000.000")).build();
        when(accountRepository.findByUserId(userId)).thenReturn(Optional.of(account));

        AccountResponse response = service.getByUserId(userId);

        assertThat(response.accountNumber()).isEqualTo("TN0000000001");
        assertThat(response.balance()).isEqualByComparingTo("5000.000");
    }

    @Test
    void missingAccountThrowsNotFound() {
        UUID userId = UUID.randomUUID();
        when(accountRepository.findByUserId(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getByUserId(userId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}