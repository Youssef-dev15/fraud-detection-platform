package org.example.backend.transaction.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.account.enums.AccountStatus;
import org.example.backend.account.model.Account;
import org.example.backend.account.repository.AccountRepository;
import org.example.backend.common.DTO.PageResponse;
import org.example.backend.common.exception.BusinessRuleException;
import org.example.backend.common.exception.ResourceNotFoundException;
import org.example.backend.common.exception.ScoringUnavailableException;
import org.example.backend.scoring.dto.ScoringRequest;
import org.example.backend.scoring.dto.ScoringResponse;
import org.example.backend.scoring.service.IScoringService;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TransactionService implements ItransactionService{

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final IScoringService scoringService;
    private final IDecisionService decisionService;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    // NOT @Transactional on purpose: the scoring call must not hold a database connection
    @Override
    public TransactionResponse create(UUID userId, CreateTransactionRequest request) {
        // 1. Read and validate (no lock)
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException("User is not active");
        }
        Account origin = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
        if (origin.getStatus() == AccountStatus.SUSPENDED) {
            throw new BusinessRuleException("Account is suspended");
        }
        Account dest = resolveDestination(request, origin);

        TransactionType type = request.type();
        BigDecimal amount = request.amount().setScale(3);
        boolean debit = type != TransactionType.CASH_IN;
        if (debit && origin.getBalance().compareTo(amount) < 0) {
            throw new BusinessRuleException("Insufficient funds");
        }

        // 2. Projected balances: the snapshot the model will see
        BigDecimal oldOrig = origin.getBalance();
        BigDecimal newOrig = debit ? oldOrig.subtract(amount) : oldOrig.add(amount);
        BigDecimal oldDest = dest == null ? BigDecimal.ZERO : dest.getBalance();
        BigDecimal newDest = dest == null ? BigDecimal.ZERO : oldDest.add(amount);

        // 3. Scoring: no lock, no database transaction
        Scoring scoring = score(type, amount, oldOrig, oldDest);

        // 4. Decision
        TransactionStatus status = decide(scoring, origin.getStatus());

        Transaction tx = Transaction.builder()
                .originAccount(origin).destAccount(dest)
                .type(type).amount(amount)
                .oldBalanceOrig(oldOrig).newBalanceOrig(newOrig)
                .oldBalanceDest(oldDest).newBalanceDest(newDest)
                .riskScore(scoring.riskScore())
                .scoringStatus(scoring.status())
                .modelVersion(scoring.modelVersion())
                .featuresSnapshot(scoring.features())
                .status(status)
                .build();

        // 5. Short database transaction: lock + write
        return transactionTemplate.execute(ignored -> persist(tx, debit, userId));
    }
    @Override
    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> history(UUID userId, int page, int size) {
        Account account = findAccount(userId);
        // Sort is fixed on the server: clients must not choose the sorted column
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(
                transactionRepository.findHistory(account.getId(), pageable)
                        .map(TransactionResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public TransactionResponse getById(UUID userId, UUID transactionId) {
        Account account = findAccount(userId);
        // Not mine and does not exist give the same answer: 404
        return transactionRepository.findVisibleById(transactionId, account.getId())
                .map(TransactionResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found"));
    }

    private Account findAccount(UUID userId) {
        return accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
    }

    private Account resolveDestination(CreateTransactionRequest request, Account origin) {
        boolean isTransfer = request.type() == TransactionType.TRANSFER;
        String number = request.destinationAccountNumber();
        boolean hasDestination = number != null && !number.isBlank();

        if (isTransfer && !hasDestination) {
            throw new BusinessRuleException("Destination account is required for a transfer");
        }
        if (!isTransfer && hasDestination) {
            throw new BusinessRuleException("Destination account is only allowed for a transfer");
        }
        if (!isTransfer) {
            return null;
        }
        Account dest = accountRepository.findByAccountNumber(number.trim())
                .orElseThrow(() -> new BusinessRuleException("Destination account not found"));
        if (dest.getId().equals(origin.getId())) {
            throw new BusinessRuleException("Cannot transfer to the same account");
        }
        if (dest.getStatus() == AccountStatus.SUSPENDED) {
            throw new BusinessRuleException("Destination account is suspended");
        }
        return dest;
    }

    private Scoring score(TransactionType type, BigDecimal amount,
                          BigDecimal oldOrig, BigDecimal oldDest) {
        // What the model sees, kept for audit and future retraining
        Map<String, Object> features = new LinkedHashMap<>();
        features.put("type", type.name());
        features.put("amount", amount);
        features.put("oldbalanceOrg", oldOrig);
        features.put("oldbalanceDest", oldDest);
        try {
            ScoringResponse response = scoringService.score(
                    new ScoringRequest(type.name(), amount, oldOrig, oldDest));
            BigDecimal risk = BigDecimal.valueOf(response.score()).setScale(4, RoundingMode.HALF_UP);
            return new Scoring(risk, ScoringStatus.OK, response.modelVersion(), features);
        } catch (ScoringUnavailableException e) {
            return new Scoring(null, ScoringStatus.UNAVAILABLE, null, features);
        }
    }

    private TransactionStatus decide(Scoring scoring, AccountStatus accountStatus) {
        if (scoring.status() == ScoringStatus.UNAVAILABLE) {
            return TransactionStatus.PENDING_REVIEW;
        }
        // Decide on the stored (rounded) score so the database and the decision always agree
        TransactionStatus status = decisionService.decide(scoring.riskScore().doubleValue());
        // An account under review never gets automatic approval
        if (status == TransactionStatus.APPROVED && accountStatus == AccountStatus.UNDER_REVIEW) {
            return TransactionStatus.PENDING_REVIEW;
        }
        return status;
    }

    // Runs inside the TransactionTemplate: we are already in the transaction here
    private TransactionResponse persist(Transaction tx, boolean debit, UUID userId) {
        if (tx.getStatus() == TransactionStatus.APPROVED) {
            applyBalances(tx, debit); // may downgrade the status to PENDING_REVIEW
        }
        if (tx.getStatus() != TransactionStatus.PENDING_REVIEW) {
            tx.setDecidedAt(Instant.now(clock)); // automatic decision
        }
        Transaction saved = transactionRepository.save(tx);
        eventPublisher.publishEvent(
                new TransactionCreatedEvent(saved.getId(), userId, saved.getStatus()));
        return TransactionResponse.from(saved);
    }

    private void applyBalances(Transaction tx, boolean debit) {
        Account origin = tx.getOriginAccount();
        Account dest = tx.getDestAccount();

        // Lock in a fixed order (by id): A->B and B->A can never block each other
        List<UUID> ids = new ArrayList<>();
        ids.add(origin.getId());
        if (dest != null) {
            ids.add(dest.getId());
        }
        Collections.sort(ids);
        Map<UUID, Account> locked = new HashMap<>();
        for (UUID id : ids) {
            locked.put(id, accountRepository.findByIdForUpdate(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Account not found")));
        }
        Account lockedOrigin = locked.get(origin.getId());
        Account lockedDest = dest == null ? null : locked.get(dest.getId());

        // Re-check with fresh data: things may have changed while we were scoring
        if (lockedOrigin.getStatus() == AccountStatus.SUSPENDED) {
            throw new BusinessRuleException("Account is suspended");
        }
        if (lockedOrigin.getStatus() == AccountStatus.UNDER_REVIEW) {
            tx.setStatus(TransactionStatus.PENDING_REVIEW); // no automatic approval anymore
            return;
        }
        if (lockedDest != null && lockedDest.getStatus() == AccountStatus.SUSPENDED) {
            throw new BusinessRuleException("Destination account is suspended");
        }
        BigDecimal oldOrig = lockedOrigin.getBalance();
        if (debit && oldOrig.compareTo(tx.getAmount()) < 0) {
            throw new BusinessRuleException("Insufficient funds");
        }

        // Real balances: the ledger columns store the true before/after values
        BigDecimal newOrig = debit ? oldOrig.subtract(tx.getAmount()) : oldOrig.add(tx.getAmount());
        lockedOrigin.setBalance(newOrig);
        tx.setOriginAccount(lockedOrigin);
        tx.setOldBalanceOrig(oldOrig);
        tx.setNewBalanceOrig(newOrig);

        if (lockedDest != null) {
            BigDecimal oldDest = lockedDest.getBalance();
            BigDecimal newDest = oldDest.add(tx.getAmount());
            lockedDest.setBalance(newDest);
            tx.setDestAccount(lockedDest);
            tx.setOldBalanceDest(oldDest);
            tx.setNewBalanceDest(newDest);
        }
        // No explicit save: the accounts are managed, Hibernate writes them at commit
    }


    private record Scoring(BigDecimal riskScore, ScoringStatus status,
                           String modelVersion, Map<String, Object> features) {}
}