package com.bank.genreal.service;

import com.bank.genreal.dto.Transactions.*;
import com.bank.genreal.entity.Account;
import com.bank.genreal.entity.BankTransaction;
import com.bank.genreal.entity.Customer.Role;
import com.bank.genreal.entity.LedgerEntry;
import com.bank.genreal.exception.BankException;
import com.bank.genreal.repository.AccountRepository;
import com.bank.genreal.repository.LedgerRepository;
import com.bank.genreal.repository.TransactionRepository;
import com.bank.genreal.security.CurrentCustomer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static com.bank.genreal.entity.BankTransaction.Type.*;
import static com.bank.genreal.exception.BankException.Code.*;

/** Posts deposits, withdrawals, and transfers in database transactions. */
@Service
@Transactional
@RequiredArgsConstructor
public class PostingService {
    private final CurrentCustomer current;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final LedgerRepository ledger;
    private final AuditService audit;

    /** Posts a deposit from the internal clearing account. */
    public Receipt deposit(UUID account, Funds funds, String key) {
        return post(PostingRequest.cash(DEPOSIT, account, funds, key));
    }

    /** Posts a withdrawal to the internal clearing account. */
    public Receipt withdraw(UUID account, Funds funds, String key) {
        return post(PostingRequest.cash(WITHDRAWAL, account, funds, key));
    }

    /** Posts a transfer between customer accounts. */
    public Receipt transfer(Transfer transfer, String key) {
        return post(PostingRequest.transfer(transfer, key));
    }

    /** Serializes customer requests, locks accounts, flushes one posting, and returns its receipt. */
    private Receipt post(PostingRequest request) {
        UUID actor = current.lockFor(Role.CUSTOMER).getId();
        String hash = request.fingerprint();
        var prior = transactions.findByInitiatedByAndRequestKey(actor, request.key());
        if (prior.isPresent()) {
            BankTransaction original = prior.get();
            original.verifyRetry(hash);
            return receipt(original, request.accountId());
        }

        String number = request.type() == TRANSFER ? request.recipient() : "INTERNAL";
        UUID otherId = accounts.findIdByNumber(number).orElseThrow(() -> new BankException(RECIPIENT_UNAVAILABLE));
        var locked = accounts.lockInOrder(List.of(request.accountId(), otherId));
        Account own = find(locked, request.accountId());
        Account other = find(locked, otherId);
        var transaction = new BankTransaction(actor, request.key(), hash, request.type(), request.amount(), own, other);

        // Flush the insert so the PostgreSQL trigger has populated the immutable receipt.
        transactions.saveAndFlush(transaction);
        audit.record(actor, request.type().name(), transaction.getId());
        return receipt(transaction, own.getId());
    }

    /** Selects a requested account from the locked rows or reports it missing. */
    private static Account find(List<Account> locked, UUID id) {
        return locked.stream().filter(a -> a.getId().equals(id)).findFirst()
                .orElseThrow(() -> new BankException(NOT_FOUND));
    }

    /** Builds the original receipt from the immutable ledger entry. */
    private Receipt receipt(BankTransaction transaction, UUID account) {
        var id = new LedgerEntry.Id(transaction.getId(), account);
        var entry = ledger.findById(id).orElseThrow(() -> new IllegalStateException("Missing posted entry"));
        return Receipt.from(transaction, entry);
    }
}
