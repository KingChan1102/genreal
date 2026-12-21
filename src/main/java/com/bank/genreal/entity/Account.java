package com.bank.genreal.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import static com.bank.genreal.exception.BankException.require;
import static com.bank.genreal.exception.BankException.Code.*;

/** Models an account and validates ownership, status, and balance transitions. */
@Entity
@Table(name = "accounts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account {
    public enum Type { SAVINGS, CURRENT, CLEARING }
    public enum Status { ACTIVE, FROZEN, CLOSED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", updatable = false)
    private Customer owner;

    @Column(updatable = false)
    private String accountNumber;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Type type;

    @Enumerated(EnumType.STRING)
    @Column(insertable = false)
    private Status status = Status.ACTIVE;

    @Column(insertable = false, updatable = false)
    private String currency = "INR";

    @Column(precision = 19, scale = 2, insertable = false, updatable = false)
    private BigDecimal balance = new BigDecimal("0.00");

    @Generated
    @Column(updatable = false)
    private Instant createdAt;

    /** Constructs a customer account with a server-generated public account number. */
    public static Account open(Customer owner, Type type, String currency) {
        require((type == Type.SAVINGS || type == Type.CURRENT) && "INR".equals(currency), INVALID_ACCOUNT);
        Account account = new Account();
        account.owner = owner;
        account.type = type;
        account.accountNumber = UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        return account;
    }

    /** Rejects access when this account does not belong to the given customer. */
    public void requireOwner(UUID customerId) {
        require(owner != null && owner.getId().equals(customerId), NOT_FOUND);
    }

    /** Moves a zero-balance active account to the closed state. */
    public void close() {
        require(status == Status.ACTIVE && balance.signum() == 0, CANNOT_CLOSE);
        status = Status.CLOSED;
    }

    /** Freezes or reactivates a customer account that has not been closed. */
    public void changeStatus(Status next) {
        require(next == Status.ACTIVE || next == Status.FROZEN, INVALID_STATUS);
        require(type != Type.CLEARING && status != Status.CLOSED, ACCOUNT_UNAVAILABLE);
        status = next;
    }

    /** Checks that a proposed debit or credit stays within balance rules and numeric limits. */
    public void checkMovement(BigDecimal delta) {
        BigDecimal result = balance.add(delta);
        require(type == Type.CLEARING || result.signum() >= 0, INSUFFICIENT_FUNDS);
        require(result.precision() <= 19, BALANCE_LIMIT);
    }
}
