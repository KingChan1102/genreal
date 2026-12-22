package com.bank.genreal.repository;

import com.bank.genreal.entity.BankTransaction;
import com.bank.genreal.entity.LedgerEntry;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Appends ledger entries and reads them for receipts and statements. */
public interface LedgerRepository extends Repository<LedgerEntry, LedgerEntry.Id> {
    /** Saves the debit and credit in the current posting transaction. */
    List<LedgerEntry> saveAll(Iterable<LedgerEntry> entries);

    /** Finds the immutable entry for one transaction and account. */
    Optional<LedgerEntry> findById(LedgerEntry.Id id);

    /** Returns only the transaction entries owned by a customer. */
    @Query("""
        select e from LedgerEntry e join fetch e.transaction
        where e.id.transactionId = :transactionId and e.account.owner.id = :ownerId
        order by e.signedAmount
        """)
    List<LedgerEntry> visibleEntries(UUID transactionId, UUID ownerId);

    /** Loads filtered account entries before a cursor in statement order. */
    @Query("""
        select e from LedgerEntry e join fetch e.transaction t
        where e.id.accountId = :accountId and e.createdAt >= :start and e.createdAt < :end
        and (:type is null or t.type = :type)
        and (e.createdAt, e.id.transactionId) < (:time, :id)
        order by e.createdAt desc, e.id.transactionId desc
        """)
    List<LedgerEntry> history(UUID accountId, Instant start, Instant end, BankTransaction.Type type,
                              Instant time, UUID id, Limit limit);
}
