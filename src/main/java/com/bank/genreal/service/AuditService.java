package com.bank.genreal.service;

import com.bank.genreal.dto.Accounts.Audit;
import com.bank.genreal.dto.CursorPage;
import com.bank.genreal.entity.AuditEvent;
import com.bank.genreal.entity.Customer.Role;
import com.bank.genreal.repository.AuditRepository;
import com.bank.genreal.security.CurrentCustomer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Writes audit events and lists them for administrators. */
@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditRepository events;
    private final CurrentCustomer current;

    /** Adds an audit event to the transaction already in progress. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID actor, String event, UUID resource) {
        events.save(new AuditEvent(actor, event, resource));
    }

    /** Returns a cursor page of audit events to an administrator. */
    @Transactional(readOnly = true)
    public CursorPage<Audit> recent(String cursor, int limit) {
        current.requireRole(Role.ADMIN);
        var key = CursorPage.parse(cursor, limit);
        var rows = events.recent(key.time(), key.id(), Limit.of(limit + 1));
        return CursorPage.from(rows, limit, e -> new CursorPage.Key(e.getCreatedAt(), e.getId()), Audit::from);
    }
}
