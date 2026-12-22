package com.bank.genreal.service;

import com.bank.genreal.dto.Accounts.AccountStatus;
import com.bank.genreal.dto.Accounts.CustomerStatus;
import com.bank.genreal.entity.Customer;
import com.bank.genreal.exception.BankException;
import com.bank.genreal.repository.AccountRepository;
import com.bank.genreal.repository.CustomerRepository;
import com.bank.genreal.repository.RefreshTokenRepository;
import com.bank.genreal.security.CurrentCustomer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

import static com.bank.genreal.entity.Customer.Role.ADMIN;
import static com.bank.genreal.exception.BankException.Code.*;

/** Coordinates administrator account and customer status changes. */
@Service
@RequiredArgsConstructor
public class AdminService {
    private final CurrentCustomer current;
    private final AccountRepository accounts;
    private final CustomerRepository customers;
    private final RefreshTokenRepository tokens;
    private final AuditService audit;
    private final Clock clock;

    /** Locks an account, changes its state, and records the administrator action. */
    @Transactional
    public AccountStatus changeAccount(UUID id, AccountStatus update) {
        UUID admin = current.lockFor(ADMIN).getId();
        var account = accounts.findLockedById(id).orElseThrow(() -> new BankException(ACCOUNT_UNAVAILABLE));
        account.changeStatus(update.status());
        audit.record(admin, "ACCOUNT_" + update.status(), id);
        return update;
    }

    /** Locks a customer, changes its status, revokes sessions on suspension, and audits it. */
    @Transactional
    public CustomerStatus changeCustomer(UUID id, CustomerStatus update) {
        UUID admin = current.lockFor(ADMIN).getId();
        var user = customers.findLockedById(id).orElseThrow(() -> new BankException(NOT_FOUND));
        user.changeStatus(update.status());
        if (update.status() == Customer.Status.SUSPENDED) {
            tokens.revokeAll(id, clock.instant());
        }
        audit.record(admin, "CUSTOMER_" + update.status(), id);
        return update;
    }
}
