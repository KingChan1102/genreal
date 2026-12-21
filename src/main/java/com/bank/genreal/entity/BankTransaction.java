package com.bank.genreal.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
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
    private UUID sourceId;
    private UUID destinationId;

    /** Checks both sides of a proposed posting before creating its immutable transaction. */
    public BankTransaction(UUID actor, String key, String hash, Type type, BigDecimal amount,
                           Account own, Account other) {
        own.requireOwner(actor);
        require(!own.getId().equals(other.getId()), SAME_ACCOUNT);
        require(own.getStatus() == Account.Status.ACTIVE, ACCOUNT_INACTIVE);
        require(other.getStatus() == Account.Status.ACTIVE, RECIPIENT_UNAVAILABLE);
        require((type == Type.TRANSFER) == (other.getType() != Account.Type.CLEARING), INVALID_RECIPIENT);
        require(amount.signum() > 0 && amount.scale() == 2, INVALID_AMOUNT);

        Account source = type == Type.DEPOSIT ? other : own;
        Account destination = type == Type.DEPOSIT ? own : other;
        source.checkMovement(amount.negate());
        destination.checkMovement(amount);

        this.initiatedBy = actor;
        this.requestKey = key;
        this.requestHash = hash;
        this.type = type;
        this.amount = amount;
        this.sourceId = source.getId();
        this.destinationId = destination.getId();
    }

    /** Rejects reuse of an idempotency key for a different normalized operation. */
    public void verifyRetry(String fingerprint) {
        require(requestHash.equals(fingerprint), IDEMPOTENCY_CONFLICT);
    }
}
