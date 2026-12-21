package com.bank.genreal.dto;

import com.bank.genreal.entity.Account;
import com.bank.genreal.entity.AuditEvent;
import com.bank.genreal.entity.Customer;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

/** Groups account and audit request and response shapes. */
public final class Accounts {
    /** Prevents instantiation of this DTO grouping class. */
    private Accounts() {}

    /** Account type and currency requested by a customer. */
    public record Open(Account.Type type, String currency) {}
    /** Administrator request to freeze or reactivate an account. */
    public record AccountStatus(@NotNull Account.Status status) {}
    /** Administrator request to suspend or reactivate a customer. */
    public record CustomerStatus(@NotNull Customer.Status status) {}

    /** Public account identity, status, and balance. */
    public record Details(UUID id, String accountNumber, Account.Type type, String currency,
                          Account.Status status, String balance, Instant createdAt) {
        /** Maps a persistent account to its public response fields. */
        public static Details from(Account account) {
            return new Details(account.getId(), account.getAccountNumber(), account.getType(),
                    account.getCurrency(), account.getStatus(), account.getBalance().toPlainString(),
                    account.getCreatedAt());
        }
    }

    /** An administrator-visible audit event. */
    public record Audit(UUID id, UUID actorId, String eventType, UUID resourceId, Instant createdAt) {
        /** Maps a stored audit event to its public response fields. */
        public static Audit from(AuditEvent event) {
            return new Audit(event.getId(), event.getActorId(), event.getEventType(),
                    event.getResourceId(), event.getCreatedAt());
        }
    }
}
