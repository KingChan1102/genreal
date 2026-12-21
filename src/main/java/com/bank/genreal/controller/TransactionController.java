package com.bank.genreal.controller;

import com.bank.genreal.dto.CursorPage;
import com.bank.genreal.dto.Transactions.*;
import com.bank.genreal.entity.BankTransaction.Type;
import com.bank.genreal.service.PostingService;
import com.bank.genreal.service.StatementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Exposes money movements and account statements. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class TransactionController {
    private final PostingService posting;
    private final StatementService statements;

    /** Posts a simulated deposit using an idempotency key. */
    @PostMapping("/accounts/{id}/deposits")
    @ResponseStatus(HttpStatus.CREATED)
    public Receipt deposit(@PathVariable UUID id, @RequestBody Funds funds,
                           @RequestHeader("Idempotency-Key") String key) {
        return posting.deposit(id, funds, key);
    }

    /** Posts a simulated withdrawal using an idempotency key. */
    @PostMapping("/accounts/{id}/withdrawals")
    @ResponseStatus(HttpStatus.CREATED)
    public Receipt withdraw(@PathVariable UUID id, @RequestBody Funds funds,
                            @RequestHeader("Idempotency-Key") String key) {
        return posting.withdraw(id, funds, key);
    }

    /** Posts an account-to-account transfer using an idempotency key. */
    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    public Receipt transfer(@RequestBody Transfer request, @RequestHeader("Idempotency-Key") String key) {
        return posting.transfer(request, key);
    }

    /** Returns transaction entries visible to the authenticated customer. */
    @GetMapping("/transactions/{id}")
    public List<Entry> detail(@PathVariable UUID id) {
        return statements.detail(id);
    }

    /** Returns a filtered cursor page of entries for an owned account. */
    @GetMapping("/accounts/{id}/transactions")
    public CursorPage<Entry> history(@PathVariable UUID id,
                                     @RequestParam(required = false) Instant from,
                                     @RequestParam(required = false) Instant to,
                                     @RequestParam(required = false) Type type,
                                     @RequestParam(required = false) String cursor,
                                     @RequestParam(defaultValue = "20") int limit) {
        return statements.history(id, from, to, type, cursor, limit);
    }
}
