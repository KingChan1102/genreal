package com.bank.genreal.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Models one immutable signed movement for an account. */
@Entity
@Table(name = "ledger_entries")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LedgerEntry {
    /** Identifies one account's entry within a posted transaction. */
    @Embeddable
    public record Id(@Column(name = "transaction_id") UUID transactionId,
                     @Column(name = "account_id") UUID accountId) {}

    @EmbeddedId
    private Id id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_id", insertable = false, updatable = false)
    private BankTransaction transaction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", insertable = false, updatable = false)
    private Account account;

    @Column(precision = 19, scale = 2)
    private BigDecimal signedAmount;
    @Column(precision = 19, scale = 2)
    private BigDecimal balanceAfter;
    private Instant createdAt;

    /** Captures the source balance immediately after the debit. */
    public static LedgerEntry debit(BankTransaction transaction) {
        return new LedgerEntry(transaction, transaction.getSource(), transaction.getAmount().negate());
    }

    /** Captures the destination balance immediately after the credit. */
    public static LedgerEntry credit(BankTransaction transaction) {
        return new LedgerEntry(transaction, transaction.getDestination(), transaction.getAmount());
    }

    /** Both entries share a transaction ID and timestamp but have distinct account IDs. */
    private LedgerEntry(BankTransaction transaction, Account account, BigDecimal signedAmount) {
        this.id = new Id(transaction.getId(), account.getId());
        this.transaction = transaction;
        this.account = account;
        this.signedAmount = signedAmount;
        this.balanceAfter = account.getBalance();
        this.createdAt = transaction.getCreatedAt();
    }
}
