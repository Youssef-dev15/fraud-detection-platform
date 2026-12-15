package org.example.backend.transaction.repository;

import org.example.backend.transaction.enums.TransactionStatus;
import org.example.backend.transaction.model.Transaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    // My history: what I sent, plus transfers I received once they are approved
    @EntityGraph(attributePaths = {"originAccount", "destAccount"})
    @Query("""
            select t from Transaction t
            where t.originAccount.id = :accountId
               or (t.destAccount.id = :accountId and t.status in :received)
            """)
    Page<Transaction> findHistory(@Param("accountId") UUID accountId,
                                  @Param("received") Collection<TransactionStatus> received,
                                  Pageable pageable);

    default Page<Transaction> findHistory(UUID accountId, Pageable pageable) {
        return findHistory(accountId, RECEIVED_VISIBLE, pageable);
    }

    // Same visibility rule for one transaction. Empty result = not mine (or does not exist)
    @EntityGraph(attributePaths = {"originAccount", "destAccount"})
    @Query("""
            select t from Transaction t
            where t.id = :id
              and (t.originAccount.id = :accountId
                   or (t.destAccount.id = :accountId and t.status in :received))
            """)
    Optional<Transaction> findVisibleById(@Param("id") UUID id,
                                          @Param("accountId") UUID accountId,
                                          @Param("received") Collection<TransactionStatus> received);

    default Optional<Transaction> findVisibleById(UUID id, UUID accountId) {
        return findVisibleById(id, accountId, RECEIVED_VISIBLE);
    }

    List<TransactionStatus> RECEIVED_VISIBLE =
            List.of(TransactionStatus.APPROVED, TransactionStatus.APPROVED_BY_ANALYST);

}