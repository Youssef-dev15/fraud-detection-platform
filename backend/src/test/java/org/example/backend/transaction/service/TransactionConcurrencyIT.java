package org.example.backend.transaction.service;

import org.example.backend.account.model.Account;
import org.example.backend.account.repository.AccountRepository;
import org.example.backend.common.exception.BusinessRuleException;
import org.example.backend.scoring.dto.ScoringResponse;
import org.example.backend.scoring.service.IScoringService;
import org.example.backend.transaction.dto.CreateTransactionRequest;
import org.example.backend.transaction.enums.TransactionType;
import org.example.backend.transaction.repository.TransactionRepository;
import org.example.backend.user.enums.Role;
import org.example.backend.user.enums.UserStatus;
import org.example.backend.user.model.User;
import org.example.backend.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class TransactionConcurrencyIT {

    @Autowired ItransactionService  transactionService;
    @Autowired
    UserRepository userRepository;
    @Autowired
    AccountRepository accountRepository;
    @Autowired
    TransactionRepository transactionRepository;
    @Autowired
    TransactionTemplate transactionTemplate;

    @MockitoBean
    IScoringService scoringService; // no real FastAPI in tests

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        accountRepository.deleteAll();
        userRepository.deleteAll();
        when(scoringService.score(any())).thenReturn(new ScoringResponse(0.05, "test")); // always low risk
    }

    private Account createClient(String email, String number, String balance) {
        User user = userRepository.save(User.builder()
                .email(email).passwordHash("x").fullName("Test")
                .role(Role.CLIENT).status(UserStatus.ACTIVE).build());
        return accountRepository.save(Account.builder()
                .user(user).accountNumber(number).balance(new BigDecimal(balance)).build());
    }

    private CreateTransactionRequest payment(String amount) {
        return new CreateTransactionRequest(TransactionType.PAYMENT, new BigDecimal(amount), null);
    }

    // Starts all tasks at the same instant, to maximize the chance of a collision
    private <T> List<T> runConcurrently(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (Callable<T> task : tasks) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return task.call();
            }));
        }
        ready.await();
        start.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> future : futures) {
            results.add(future.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return results;
    }

    @Test
    void concurrentPaymentsNeverOverdrawTheAccount() throws Exception {
        Account account = createClient("a@test.tn", "TN0000000001", "1000.000");
        UUID userId = account.getUser().getId();

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> {
                try {
                    transactionService.create(userId, payment("200.000"));
                    return true;
                } catch (BusinessRuleException e) {
                    return false; // insufficient funds
                }
            });
        }

        long successes = runConcurrently(tasks).stream().filter(Boolean::booleanValue).count();

        assertThat(successes).isEqualTo(5);
        assertThat(accountRepository.findById(account.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo("0.000");
    }

    @Test
    void crossTransfersDoNotDeadlockAndConserveMoney() throws Exception {
        Account a = createClient("a@test.tn", "TN0000000001", "1000.000");
        Account b = createClient("b@test.tn", "TN0000000002", "1000.000");
        UUID userA = a.getUser().getId();
        UUID userB = b.getUser().getId();

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            tasks.add(() -> {
                transactionService.create(userA, new CreateTransactionRequest(
                        TransactionType.TRANSFER, new BigDecimal("10.000"), "TN0000000002"));
                return true;
            });
            tasks.add(() -> {
                transactionService.create(userB, new CreateTransactionRequest(
                        TransactionType.TRANSFER, new BigDecimal("10.000"), "TN0000000001"));
                return true;
            });
        }

        runConcurrently(tasks); // any exception (deadlock, timeout) fails the test here

        BigDecimal balanceA = accountRepository.findById(a.getId()).orElseThrow().getBalance();
        BigDecimal balanceB = accountRepository.findById(b.getId()).orElseThrow().getBalance();
        assertThat(balanceA.add(balanceB)).isEqualByComparingTo("2000.000");
        assertThat(transactionRepository.count()).isEqualTo(8);
    }

    @Test
    void lockWaitTimesOutInsteadOfBlockingForever() throws Exception {
        Account account = createClient("a@test.tn", "TN0000000001", "1000.000");
        UUID userId = account.getUser().getId();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();

        // Another worker holds the lock on the account for up to 15 seconds
        pool.submit(() -> transactionTemplate.executeWithoutResult(status -> {
            accountRepository.findByIdForUpdate(account.getId());
            locked.countDown();
            try {
                release.await(15, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        locked.await();

        try {
            assertThatThrownBy(() -> transactionService.create(userId, payment("10.000")))
                    .isInstanceOf(PessimisticLockingFailureException.class);
        } finally {
            release.countDown();
            pool.shutdown();
        }
    }
}