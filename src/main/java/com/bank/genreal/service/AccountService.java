package com.bank.genreal.service;

import com.bank.genreal.dto.Accounts.Details;
import com.bank.genreal.dto.Accounts.Open;
import com.bank.genreal.dto.CursorPage;
import com.bank.genreal.entity.Account;
import com.bank.genreal.exception.BankException;
import com.bank.genreal.repository.AccountRepository;
import com.bank.genreal.security.CurrentCustomer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static com.bank.genreal.entity.Customer.Role.CUSTOMER;
import static com.bank.genreal.exception.BankException.Code.NOT_FOUND;

/** Coordinates customer account creation, lookup, listing, and closure. */
@Service
@RequiredArgsConstructor
public class AccountService {
    private final AccountRepository accounts;
    private final CurrentCustomer current;
    private final AuditService audit;

    /** Creates an owned account and records its opening audit event in one transaction. */
    @Transactional
    public Details open(Open request) {
        var owner = current.lockFor(CUSTOMER);
        Account account = Account.open(owner, request.type(), request.currency());
        accounts.saveAndFlush(account);
        audit.record(owner.getId(), "OPEN_ACCOUNT", account.getId());
        return Details.from(account);
    }

    /** Returns an owned account as a public response. */
    @Transactional(readOnly = true)
    public Details details(UUID id) {
        var account = accounts.findByIdAndOwnerId(id, current.requireRole(CUSTOMER))
                .orElseThrow(() -> new BankException(NOT_FOUND));
        return Details.from(account);
    }

    /** Returns the current customerâ€™s accounts with cursor pagination. */
    @Transactional(readOnly = true)
    public CursorPage<Details> list(String cursor, int limit) {
        UUID owner = current.requireRole(CUSTOMER);
        var key = CursorPage.parse(cursor, limit);
        var rows = accounts.statementPage(owner, key.time(), key.id(), Limit.of(limit + 1));
        return CursorPage.from(rows, limit, a -> new CursorPage.Key(a.getCreatedAt(), a.getId()), Details::from);
    }

    /** Locks an owned account, closes it when empty, and records the change. */
    @Transactional
    public Details close(UUID id) {
        UUID owner = current.lockFor(CUSTOMER).getId();
        Account account = accounts.findLockedById(id).orElseThrow(() -> new BankException(NOT_FOUND));
        account.requireOwner(owner);
        account.close();
        audit.record(owner, "CLOSE_ACCOUNT", id);
        return Details.from(account);
    }
}
