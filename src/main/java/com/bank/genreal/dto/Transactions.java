package com.bank.genreal.dto;

import com.bank.genreal.entity.BankTransaction;
import com.bank.genreal.entity.LedgerEntry;

import java.time.Instant;
import java.util.UUID;

/** Groups money movement requests and ledger responses. */
public final class Transactions {
    /** Prevents instantiation of this DTO grouping class. */
    private Transactions() {}

    /** Decimal amount and currency for a deposit or withdrawal. */
    public record Funds(String amount, String currency) {}
    /** Source account, recipient number, and amount for a transfer. */
    public record Transfer(UUID sourceAccountId, String destinationAccountNumber, String amount, String currency) {}

    /** A posted operation and the initiating account's balance afterward. */
    public record Receipt(UUID transactionId, String reference, BankTransaction.Type type, String status,
                          String amount, String currency, String accountBalanceAfter, Instant createdAt) {
        /** Builds a posting receipt from the transaction and its account ledger entry. */
        public static Receipt from(BankTransaction transaction, LedgerEntry entry) {
            return new Receipt(transaction.getId(), transaction.getId().toString(), transaction.getType(),
                    "POSTED", transaction.getAmount().toPlainString(), "INR",
                    entry.getBalanceAfter().toPlainString(), entry.getCreatedAt());
        }
    }

    /** One signed movement and its resulting account balance. */
    public record Entry(UUID transactionId, UUID accountId, String reference, BankTransaction.Type type,
                        String signedAmount, String currency, String balanceAfter, Instant createdAt) {
        /** Maps a ledger entry and its transaction type to a statement item. */
        public static Entry from(LedgerEntry entry) {
            var id = entry.getId();
            return new Entry(id.transactionId(), id.accountId(), id.transactionId().toString(),
                    entry.getTransaction().getType(), entry.getSignedAmount().toPlainString(), "INR",
                    entry.getBalanceAfter().toPlainString(), entry.getCreatedAt());
        }
    }
}
