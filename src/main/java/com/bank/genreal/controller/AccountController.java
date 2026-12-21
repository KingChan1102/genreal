package com.bank.genreal.controller;

import com.bank.genreal.dto.Accounts.Details;
import com.bank.genreal.dto.Accounts.Open;
import com.bank.genreal.dto.CursorPage;
import com.bank.genreal.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Exposes customer account operations over HTTP. */
@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
public class AccountController {
    private final AccountService accounts;

    /** Creates a zero-balance account for the authenticated customer. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Details open(@RequestBody Open request) {
        return accounts.open(request);
    }

    /** Returns a cursor page of the customer's accounts. */
    @GetMapping
    public CursorPage<Details> list(@RequestParam(required = false) String cursor,
                                    @RequestParam(defaultValue = "20") int limit) {
        return accounts.list(cursor, limit);
    }

    /** Returns an owned account and its current balance. */
    @GetMapping("/{id}")
    public Details details(@PathVariable UUID id) {
        return accounts.details(id);
    }

    /** Closes an owned active account when its balance is zero. */
    @PostMapping("/{id}/close")
    public Details close(@PathVariable UUID id) {
        return accounts.close(id);
    }
}
