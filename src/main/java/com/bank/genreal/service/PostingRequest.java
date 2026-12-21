package com.bank.genreal.service;

import com.bank.genreal.common.Digests;
import com.bank.genreal.dto.Transactions.Funds;
import com.bank.genreal.dto.Transactions.Transfer;
import com.bank.genreal.entity.BankTransaction.Type;

import java.math.BigDecimal;
import java.util.UUID;

import static com.bank.genreal.exception.BankException.Code.*;
import static com.bank.genreal.exception.BankException.require;

/** Normalizes validated inputs for a money movement. */
record PostingRequest(Type type, UUID accountId, String recipient, BigDecimal amount, String key) {
    /** Enforces the common key, amount, and recipient rules for every posting type. */
    PostingRequest {
        require(key != null && key.matches("[ -~]{1,128}") && !key.isBlank(), INVALID_KEY);
        require(accountId != null, INVALID_ACCOUNT);
        require(amount.signum() > 0, INVALID_AMOUNT);
        if (type == Type.TRANSFER) {
            require(recipient != null && recipient.matches("[A-F0-9]{32}"), INVALID_RECIPIENT);
        }
    }

    /** Creates a validated deposit or withdrawal request. */
    static PostingRequest cash(Type type, UUID account, Funds funds, String key) {
        return new PostingRequest(type, account, null, parse(funds.amount(), funds.currency()), key);
    }

    /** Creates a validated account transfer request. */
    static PostingRequest transfer(Transfer transfer, String key) {
        return new PostingRequest(Type.TRANSFER, transfer.sourceAccountId(), transfer.destinationAccountNumber(),
                parse(transfer.amount(), transfer.currency()), key);
    }

    /** Hashes a canonical posting request for idempotent retries. */
    String fingerprint() {
        // Retain the canonical representation of existing idempotency records.
        return Digests.sha256(type + "|" + accountId + "|" + recipient + "|" + amount);
    }

    /** Validates an INR decimal amount without silently rounding its input. */
    private static BigDecimal parse(String text, String currency) {
        require("INR".equals(currency) && text != null && text.matches("[0-9]{1,17}(\\.[0-9]{1,2})?"),
                INVALID_AMOUNT_OR_CURRENCY);
        return new BigDecimal(text).setScale(2);
    }
}
