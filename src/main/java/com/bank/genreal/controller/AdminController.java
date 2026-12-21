package com.bank.genreal.controller;

import com.bank.genreal.dto.Accounts.*;
import com.bank.genreal.dto.CursorPage;
import com.bank.genreal.service.AdminService;
import com.bank.genreal.service.AuditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Exposes administrator status changes and audit history. */
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminController {
    private final AdminService admin;
    private final AuditService audit;

    /** Changes the state of a customer account as an administrator. */
    @PatchMapping("/accounts/{id}/status")
    public AccountStatus accountStatus(@PathVariable UUID id, @Valid @RequestBody AccountStatus update) {
        return admin.changeAccount(id, update);
    }

    /** Suspends or reactivates a customer as an administrator. */
    @PatchMapping("/customers/{id}/status")
    public CustomerStatus customerStatus(@PathVariable UUID id, @Valid @RequestBody CustomerStatus update) {
        return admin.changeCustomer(id, update);
    }

    /** Returns a cursor page of administrator-visible audit events. */
    @GetMapping("/audit-events")
    public CursorPage<Audit> events(@RequestParam(required = false) String cursor,
                                    @RequestParam(defaultValue = "20") int limit) {
        return audit.recent(cursor, limit);
    }
}
