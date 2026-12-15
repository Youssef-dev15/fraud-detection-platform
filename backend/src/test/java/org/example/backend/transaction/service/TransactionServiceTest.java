package org.example.backend.transaction.service;

import org.example.backend.account.enums.AccountStatus;
import org.example.backend.account.model.Account;
import org.example.backend.account.repository.AccountRepository;
import org.example.backend.common.DTO.PageResponse;
import org.example.backend.common.exception.BusinessRuleException;
import org.example.backend.common.exception.ResourceNotFoundException;
import org.example.backend.common.exception.ScoringUnavailableException;
import org.example.backend.scoring.dto.ScoringResponse;
import org.example.backend.scoring.service.IScoringService;
import org.example.backend.transaction.config.DecisionProperties;
import org.example.backend.transaction.dto.CreateTransactionRequest;
import org.example.backend.transaction.dto.TransactionResponse;
import org.example.backend.transaction.enums.ScoringStatus;
import org.example.backend.transaction.enums.TransactionStatus;
import org.example.backend.transaction.enums.TransactionType;
import org.example.backend.transaction.event.TransactionCreatedEvent;
import org.example.backend.transaction.model.Transaction;
import org.example.backend.transaction.repository.TransactionRepository;
import org.example.backend.user.enums.UserStatus;
import org.example.backend.user.model.User;
import org.example.backend.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    UserRepository userRepository;
    @Mock
    AccountRepository accountRepository;
    @Mock
    TransactionRepository transactionRepository;
    @Mock
    IScoringService scoringService;
    @Mock
    TransactionTemplate transactionTemplate;
    @Mock
    ApplicationEventPublisher eventPublisher;

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final IDecisionService decisionService =
            new DecisionService(new DecisionProperties(0.40, 0.75));

    private TransactionService service;
    private User user;
    private Account origin;
    private Account dest;

    @BeforeEach
    void setUp() {
        service = new TransactionService(userRepository, accountRepository, transactionRepository,
                scoringService, decisionService, transactionTemplate, eventPublisher, clock);

        user = User.builder().id(UUID.randomUUID()).status(UserStatus.ACTIVE).build();
        origin = Account.builder().id(UUID.randomUUID()).accountNumber("TN0000000001")
                .balance(new BigDecimal("1000.000")).build();
        dest = Account.builder().id(UUID.randomUUID()).accountNumber("TN0000000002")
                .balance(new BigDecimal("500.000")).build();

        lenient().when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        lenient().when(accountRepository.findByUserId(user.getId())).thenReturn(Optional.of(origin));
        lenient().when(accountRepository.findByAccountNumber("TN0000000002")).thenReturn(Optional.of(dest));
        lenient().when(accountRepository.findByIdForUpdate(origin.getId())).thenReturn(Optional.of(origin));
        lenient().when(accountRepository.findByIdForUpdate(dest.getId())).thenReturn(Optional.of(dest));
        lenient().when(transactionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        // Run the callback directly, as if the transaction was open
        lenient().when(transactionTemplate.execute(any())).thenAnswer(
                i -> ((TransactionCallback<?>) i.getArgument(0)).doInTransaction(null));
    }

    private CreateTransactionRequest transfer(String amount) {
        return new CreateTransactionRequest(TransactionType.TRANSFER, new BigDecimal(amount), "TN0000000002");
    }

    private void scoreIs(double score) {
        when(scoringService.score(any())).thenReturn(new ScoringResponse(score, "1.0.0"));
    }

    private Transaction savedTransaction() {
        ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void lowScoreApprovesTransferAndMovesMoney() {
        scoreIs(0.05);

        TransactionResponse response = service.create(user.getId(), transfer("100.000"));

        assertThat(response.status()).isEqualTo(TransactionStatus.APPROVED);
        assertThat(origin.getBalance()).isEqualByComparingTo("900.000");
        assertThat(dest.getBalance()).isEqualByComparingTo("600.000");
        assertThat(savedTransaction().getDecidedAt()).isEqualTo(NOW);
        verify(eventPublisher).publishEvent(any(TransactionCreatedEvent.class));
    }

    @Test
    void mediumScoreGoesToReviewWithoutTouchingBalancesOrLocks() {
        scoreIs(0.60);

        TransactionResponse response = service.create(user.getId(), transfer("100.000"));

        assertThat(response.status()).isEqualTo(TransactionStatus.PENDING_REVIEW);
        assertThat(origin.getBalance()).isEqualByComparingTo("1000.000");
        assertThat(dest.getBalance()).isEqualByComparingTo("500.000");
        assertThat(savedTransaction().getDecidedAt()).isNull();
        verify(accountRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void highScoreBlocksWithoutTouchingBalances() {
        scoreIs(0.90);

        TransactionResponse response = service.create(user.getId(), transfer("100.000"));

        assertThat(response.status()).isEqualTo(TransactionStatus.BLOCKED);
        assertThat(origin.getBalance()).isEqualByComparingTo("1000.000");
        assertThat(savedTransaction().getDecidedAt()).isEqualTo(NOW);
    }

    @Test
    void unavailableScoringGoesToReview() {
        when(scoringService.score(any())).thenThrow(new ScoringUnavailableException("down", null));

        TransactionResponse response = service.create(user.getId(), transfer("100.000"));

        Transaction saved = savedTransaction();
        assertThat(response.status()).isEqualTo(TransactionStatus.PENDING_REVIEW);
        assertThat(saved.getScoringStatus()).isEqualTo(ScoringStatus.UNAVAILABLE);
        assertThat(saved.getRiskScore()).isNull();
        assertThat(origin.getBalance()).isEqualByComparingTo("1000.000");
    }

    @Test
    void insufficientFundsIsRefusedBeforeScoring() {
        assertThatThrownBy(() -> service.create(user.getId(), transfer("2000.000")))
                .isInstanceOf(BusinessRuleException.class);

        verifyNoInteractions(scoringService);
    }

    @Test
    void accountUnderReviewNeverGetsAutomaticApproval() {
        origin.setStatus(AccountStatus.UNDER_REVIEW);
        scoreIs(0.05);

        TransactionResponse response = service.create(user.getId(), transfer("100.000"));

        assertThat(response.status()).isEqualTo(TransactionStatus.PENDING_REVIEW);
        assertThat(origin.getBalance()).isEqualByComparingTo("1000.000");
    }

    @Test
    void accountUnderReviewStillGetsBlockedOnHighScore() {
        origin.setStatus(AccountStatus.UNDER_REVIEW);
        scoreIs(0.90);

        assertThat(service.create(user.getId(), transfer("100.000")).status())
                .isEqualTo(TransactionStatus.BLOCKED);
    }

    @Test
    void cashInIncreasesBalance() {
        scoreIs(0.01);
        CreateTransactionRequest request =
                new CreateTransactionRequest(TransactionType.CASH_IN, new BigDecimal("100.000"), null);

        TransactionResponse response = service.create(user.getId(), request);

        assertThat(response.status()).isEqualTo(TransactionStatus.APPROVED);
        assertThat(origin.getBalance()).isEqualByComparingTo("1100.000");
    }

    @Test
    void suspendedAccountIsRefused() {
        origin.setStatus(AccountStatus.SUSPENDED);

        assertThatThrownBy(() -> service.create(user.getId(), transfer("100.000")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void transferWithoutDestinationIsRefused() {
        CreateTransactionRequest request =
                new CreateTransactionRequest(TransactionType.TRANSFER, new BigDecimal("100.000"), null);

        assertThatThrownBy(() -> service.create(user.getId(), request))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void transferToOwnAccountIsRefused() {
        when(accountRepository.findByAccountNumber("TN0000000001")).thenReturn(Optional.of(origin));
        CreateTransactionRequest request =
                new CreateTransactionRequest(TransactionType.TRANSFER, new BigDecimal("100.000"), "TN0000000001");

        assertThatThrownBy(() -> service.create(user.getId(), request))
                .isInstanceOf(BusinessRuleException.class);
    }
    @Test
    void detailOfAnotherUsersTransactionIsNotFound() {
        UUID txId = UUID.randomUUID();
        when(transactionRepository.findVisibleById(txId, origin.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(user.getId(), txId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void detailOfOwnTransactionIsReturned() {
        Transaction tx = Transaction.builder().id(UUID.randomUUID()).originAccount(origin)
                .type(TransactionType.PAYMENT).amount(new BigDecimal("20.000"))
                .status(TransactionStatus.APPROVED).build();
        when(transactionRepository.findVisibleById(tx.getId(), origin.getId())).thenReturn(Optional.of(tx));

        assertThat(service.getById(user.getId(), tx.getId()).id()).isEqualTo(tx.getId());
    }

    @Test
    void historyReadsTheCurrentUsersAccount() {
        Transaction tx = Transaction.builder().id(UUID.randomUUID()).originAccount(origin)
                .type(TransactionType.PAYMENT).amount(new BigDecimal("20.000"))
                .status(TransactionStatus.APPROVED).build();
        when(transactionRepository.findHistory(eq(origin.getId()), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(tx)));

        PageResponse<TransactionResponse> result = service.history(user.getId(), 0, 20);

        assertThat(result.content().size()).isEqualTo(1);
        assertThat(result.totalElements()).isEqualTo(1);
    }
}