package com.bank.genreal.repository;

import com.bank.genreal.entity.BankTransaction;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

/** Persists postings and resolves idempotent retries. */
public interface TransactionRepository extends Repository<BankTransaction, UUID> {
    /** Flushes the transaction insert so PostgreSQL posts its ledger entries. */
    BankTransaction saveAndFlush(BankTransaction transaction);

    /** Finds a prior posting by its customer-scoped idempotency key. */
    Optional<BankTransaction> findByInitiatedByAndRequestKey(UUID actor, String key);
}
