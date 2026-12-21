package com.bank.genreal.service;

import com.bank.genreal.dto.CursorPage;
import com.bank.genreal.dto.Transactions.Entry;
import com.bank.genreal.entity.BankTransaction.Type;
import com.bank.genreal.entity.Customer.Role;
import com.bank.genreal.exception.BankException;
import com.bank.genreal.repository.AccountRepository;
import com.bank.genreal.repository.LedgerRepository;
import com.bank.genreal.security.CurrentCustomer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.bank.genreal.exception.BankException.Code.*;

/** Returns customer-visible transaction details and account history. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StatementService {
    private final CurrentCustomer current;
    private final AccountRepository accounts;
    private final LedgerRepository ledger;

    /** Returns only the transaction entries visible to the current customer. */
    public List<Entry> detail(UUID id) {
        var entries = ledger.visibleEntries(id, current.requireRole(Role.CUSTOMER));
        if (entries.isEmpty()) throw new BankException(NOT_FOUND);
        return entries.stream().map(Entry::from).toList();
    }

    /** Checks account ownership and returns filtered ledger entries with a cursor. */
    public CursorPage<Entry> history(UUID accountId, Instant from, Instant to, Type type, String cursor, int limit) {
        UUID owner = current.requireRole(Role.CUSTOMER);
        accounts.findByIdAndOwnerId(accountId, owner).orElseThrow(() -> new BankException(NOT_FOUND));
        var key = CursorPage.parse(cursor, limit);
        Instant start = from == null ? Instant.parse("0001-01-01T00:00:00Z") : from;
        Instant end = to == null ? Instant.parse("9999-12-31T23:59:59Z") : to;
        BankException.require(start.isBefore(end), INVALID_RANGE);
        var rows = ledger.history(accountId, start, end, type, key.time(), key.id(), Limit.of(limit + 1));
        return CursorPage.from(rows, limit,
                e -> new CursorPage.Key(e.getCreatedAt(), e.getId().transactionId()), Entry::from);
    }
}
