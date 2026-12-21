package com.bank.genreal.service;

import com.bank.genreal.dto.Auth.*;
import com.bank.genreal.entity.Customer;
import com.bank.genreal.exception.BankException;
import com.bank.genreal.repository.CustomerRepository;
import com.bank.genreal.security.CurrentCustomer;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import static com.bank.genreal.exception.BankException.Code.*;
import static com.bank.genreal.exception.BankException.require;

/** Registers customers and checks login credentials. */
@Service
public class AuthService {
    private final CustomerRepository customers;
    private final CurrentCustomer current;
    private final PasswordEncoder passwords;
    private final AuditService audit;
    private final SessionService sessions;
    private final String dummyHash;

    /** Wires authentication dependencies and prepares a dummy password hash for unknown users. */
    public AuthService(CustomerRepository customers, CurrentCustomer current, PasswordEncoder passwords,
                       AuditService audit, SessionService sessions) {
        this.customers = customers;
        this.current = current;
        this.passwords = passwords;
        this.audit = audit;
        this.sessions = sessions;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    /** Returns the active callerâ€™s profile. */
    @Transactional(readOnly = true)
    public Profile profile() {
        return Profile.from(current.active());
    }

    /** Normalizes and validates registration, hashes the password, and audits the new customer. */
    @Transactional
    public Profile register(Registration input) {
        String email = normalize(input.email());
        require(validLength(input.password()), INVALID_PASSWORD);
        Customer user = new Customer(email, input.displayName().strip(), passwords.encode(input.password()));
        try {
            customers.saveAndFlush(user);
        } catch (DataIntegrityViolationException failure) {
            if (failure.getMostSpecificCause() instanceof java.sql.SQLException sql
                    && "23505".equals(sql.getSQLState())) throw new BankException(EMAIL_IN_USE);
            throw failure;
        }
        audit.record(user.getId(), "REGISTER", user.getId());
        return Profile.from(user);
    }

    /** Checks the password under a customer lock and creates a refresh session. */
    @Transactional(noRollbackFor = BankException.class)
    public Tokens login(Login input) {
        Customer user = customers.findByEmail(normalize(input.email())).orElse(null);
        String hash = user == null ? dummyHash : user.getPasswordHash();
        if (!validLength(input.password()) || !passwords.matches(input.password(), hash)
                || user == null || !user.isActive()) {
            UUID actor = user == null ? null : user.getId();
            audit.record(actor, "LOGIN_DENIED", actor);
            throw new BankException(INVALID_CREDENTIALS);
        }
        audit.record(user.getId(), "LOGIN", user.getId());
        return sessions.start(user);
    }

    /** Checks that a password fits BCryptâ€™s UTF-8 byte limit. */
    private static boolean validLength(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    /** Trims, lowercases, and validates an email address. */
    private static String normalize(String email) {
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        require(normalized.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"), INVALID_EMAIL);
        return normalized;
    }
}
