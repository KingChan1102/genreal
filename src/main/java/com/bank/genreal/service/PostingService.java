package com.bank.genreal.service;

import com.bank.genreal.dto.Transactions.Funds;
import com.bank.genreal.dto.Transactions.Receipt;
import com.bank.genreal.dto.Transactions.Transfer;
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

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import static com.bank.genreal.entity.BankTransaction.Type.*;
import static com.bank.genreal.exception.BankException.Code.*;

/** Each public operation runs in one Spring transaction, including its audit event. */
@Service
@Transactional
@RequiredArgsConstructor
public class PostingService {
    private static final String CLEARING_ACCOUNT_NUMBER = "INTERNAL";

    private final CurrentCustomer current;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final LedgerRepository ledger;
    private final AuditService audit;
    private final Clock clock;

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

    /** Replays a committed request or posts both sides of a new movement. */
    private Receipt post(PostingRequest request) {
        // A simultaneous retry waits for the first request to commit or roll back.
        UUID actor = current.lockFor(Role.CUSTOMER).getId();
        String hash = request.fingerprint();
        var prior = transactions.findByInitiatedByAndRequestKey(actor, request.key());
        if (prior.isPresent()) {
            BankTransaction original = prior.get();
            original.verifyRetry(hash);
            return originalReceipt(original, request.accountId());
        }

        BankTransaction transaction = prepareTransaction(actor, request, hash);
        transactions.save(transaction);

        // Both accounts are locked, managed JPA entities. Hibernate tracks the balance changes.
        transaction.getSource().debit(transaction.getAmount());
        transaction.getDestination().credit(transaction.getAmount());

        LedgerEntry debit = LedgerEntry.debit(transaction);
        LedgerEntry credit = LedgerEntry.credit(transaction);
        ledger.saveAll(List.of(debit, credit));
        audit.record(actor, transaction.getType().name(), transaction.getId());

        LedgerEntry customerEntry = request.type() == DEPOSIT ? credit : debit;
        return Receipt.from(transaction, customerEntry);
    }

    /** Locks both accounts before checking ownership, status and direction of movement. */
    private BankTransaction prepareTransaction(UUID actor, PostingRequest request, String hash) {
        String number = request.type() == TRANSFER ? request.recipient() : CLEARING_ACCOUNT_NUMBER;
        var locked = accounts.findByIdOrAccountNumberOrderByIdAsc(request.accountId(), number);
        Account own = locked.stream()
                .filter(account -> account.getId().equals(request.accountId()))
                .findFirst().orElseThrow(() -> new BankException(NOT_FOUND));
        Account other = locked.stream()
                .filter(account -> account.getAccountNumber().equals(number))
                .findFirst().orElseThrow(() -> new BankException(RECIPIENT_UNAVAILABLE));
        return new BankTransaction(actor, request.key(), hash, request.type(), request.amount(),
                own, other, clock.instant());
    }

    /** Rebuilds the receipt with the balance at posting time, even after later movements. */
    private Receipt originalReceipt(BankTransaction transaction, UUID account) {
        var id = new LedgerEntry.Id(transaction.getId(), account);
        var entry = ledger.findById(id).orElseThrow(() -> new IllegalStateException("Missing posted entry"));
        return Receipt.from(transaction, entry);
    }
}
