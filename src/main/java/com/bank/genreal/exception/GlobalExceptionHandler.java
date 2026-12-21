package com.bank.genreal.exception;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.*;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.sql.SQLException;
import java.util.Locale;
import java.util.UUID;

/** Maps application and database failures to HTTP responses. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    record ErrorBody(String code, String message, UUID correlationId) {
        /** Creates a safe client message and correlation identifier from an error code. */
        ErrorBody(String code) {
            this(code, code.replace('_', ' ').toLowerCase(Locale.ROOT), UUID.randomUUID());
        }
    }

    /** Maps a known application error code to an HTTP status and response body. */
    @ExceptionHandler(BankException.class)
    ResponseEntity<ErrorBody> businessError(BankException error) {
        int status = switch (error.code()) {
            case INVALID_USER, INVALID_CREDENTIALS, INVALID_REFRESH -> 401;
            case CUSTOMER_SUSPENDED, ACCESS_DENIED -> 403;
            case NOT_FOUND -> 404;
            case ACCOUNT_INACTIVE, ACCOUNT_UNAVAILABLE, CANNOT_CLOSE, EMAIL_IN_USE, INSUFFICIENT_FUNDS,
                    BALANCE_LIMIT, IDEMPOTENCY_CONFLICT -> 409;
            case RECIPIENT_UNAVAILABLE -> 422;
            case RATE_LIMIT -> 429;
            default -> 400;
        };
        return ResponseEntity.status(status).body(new ErrorBody(error.code().name()));
    }

    /** Returns a retryable response for temporary database failures. */
    @ExceptionHandler({TransientDataAccessException.class, DataAccessResourceFailureException.class,
            CannotCreateTransactionException.class})
    ResponseEntity<ErrorBody> unavailable() {
        return ResponseEntity.status(503).body(new ErrorBody("RETRY_LATER"));
    }

    /** Handles database errors, preserving a retry response for PostgreSQL lock timeouts. */
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ErrorBody> databaseError(DataAccessException failure) {
        if (failure.getMostSpecificCause() instanceof SQLException sql && "55P03".equals(sql.getSQLState())) {
            return unavailable();
        }
        var body = new ErrorBody("DATABASE_ERROR");
        logger.error("Database failure " + body.correlationId() + " " + failure.getClass().getSimpleName());
        return ResponseEntity.internalServerError().body(body);
    }

    /** Replaces framework validation errors with the API error envelope. */
    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        return new ResponseEntity<>(new ErrorBody("INVALID_REQUEST"), headers, status);
    }
}
