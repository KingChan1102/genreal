package com.bank.genreal.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static com.bank.genreal.exception.BankException.require;
import static com.bank.genreal.exception.BankException.Code.*;

/** Models a posted financial operation with immutable request identity. */
@Entity
@Table(name = "transactions")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BankTransaction {
    public enum Type { DEPOSIT, WITHDRAWAL, TRANSFER }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID initiatedBy;
    private String requestKey;
    private String requestHash;
    @Enumerated(EnumType.STRING)
    private Type type;
    @Column(precision = 19, scale = 2)
    private BigDecimal amount;
    private Instant createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_id")
    private Account source;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_id")
    private Account destination;

    /** Checks both sides of a proposed posting before creating its immutable transaction. */
    public BankTransaction(UUID actor, String key, String hash, Type type, BigDecimal amount,
                           Account own, Account other, Instant createdAt) {
        own.requireOwner(actor);
        require(!own.getId().equals(other.getId()), SAME_ACCOUNT);
        require(own.getStatus() == Account.Status.ACTIVE, ACCOUNT_INACTIVE);
        require(other.getStatus() == Account.Status.ACTIVE, RECIPIENT_UNAVAILABLE);
        require((type == Type.TRANSFER) == (other.getType() != Account.Type.CLEARING), INVALID_RECIPIENT);
        require(amount.signum() > 0 && amount.scale() == 2, INVALID_AMOUNT);

        // Deposits credit the caller. Withdrawals and transfers debit the caller.
        this.source = type == Type.DEPOSIT ? other : own;
        this.destination = type == Type.DEPOSIT ? own : other;

        this.initiatedBy = actor;
        this.requestKey = key;
        this.requestHash = hash;
        this.type = type;
        this.amount = amount;
        // Match PostgreSQL's timestamp precision so retries return an identical receipt.
        this.createdAt = createdAt.truncatedTo(ChronoUnit.MICROS);
    }

    /** Rejects reuse of an idempotency key for a different normalized operation. */
    public void verifyRetry(String fingerprint) {
        require(requestHash.equals(fingerprint), IDEMPOTENCY_CONFLICT);
    }
}
