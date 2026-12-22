package com.bank.genreal.repository;

import com.bank.genreal.entity.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Loads and locks account entities for account and posting services. */
public interface AccountRepository extends Repository<Account, UUID> {
    /** Writes a new account immediately so database defaults are available. */
    Account saveAndFlush(Account account);

    /** Finds an account only when it belongs to the requested customer. */
    Optional<Account> findByIdAndOwnerId(UUID id, UUID ownerId);

    /** Loads an account with a write lock for a state change. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Account> findLockedById(UUID id);

    /** Locks the customer's account and its counterparty in a consistent order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Account> findByIdOrAccountNumberOrderByIdAsc(UUID id, String accountNumber);

    /** Returns owned accounts before the cursor in descending creation order. */
    @Query("""
        select a from Account a where a.owner.id = :ownerId
        and (a.createdAt, a.id) < (:time, :id)
        order by a.createdAt desc, a.id desc
        """)
    List<Account> statementPage(UUID ownerId, Instant time, UUID id, Limit limit);
}
