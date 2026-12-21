package com.bank.genreal.exception;

/** Represents a business failure using a stable API error code. */
public final class BankException extends RuntimeException {
    public enum Code {
        INVALID_ACCOUNT, INVALID_AMOUNT_OR_CURRENCY, INVALID_AMOUNT, INVALID_KEY,
        INVALID_RECIPIENT, SAME_ACCOUNT, INVALID_CURSOR, INVALID_LIMIT, INVALID_RANGE,
        INVALID_EMAIL, INVALID_PASSWORD, INVALID_NAME, INVALID_STATUS,
        INVALID_USER, INVALID_CREDENTIALS, INVALID_REFRESH, ACCESS_DENIED, CUSTOMER_SUSPENDED,
        NOT_FOUND, EMAIL_IN_USE, ACCOUNT_INACTIVE, ACCOUNT_UNAVAILABLE, CANNOT_CLOSE,
        INSUFFICIENT_FUNDS, BALANCE_LIMIT, IDEMPOTENCY_CONFLICT, RECIPIENT_UNAVAILABLE, RATE_LIMIT
    }

    private final Code code;

    /** Creates a business exception with a stable API error code. */
    public BankException(Code code) {
        super(code.name());
        this.code = code;
    }

    /** Returns the stable application error code for an expected failure. */
    public Code code() {
        return code;
    }

    /** Throws the supplied application error when a business condition fails. */
    public static void require(boolean condition, Code code) {
        if (!condition) throw new BankException(code);
    }
}
