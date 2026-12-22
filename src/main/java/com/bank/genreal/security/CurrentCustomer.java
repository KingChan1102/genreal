package com.bank.genreal.security;

import com.bank.genreal.entity.Customer;
import com.bank.genreal.exception.BankException;
import com.bank.genreal.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

import static com.bank.genreal.exception.BankException.Code.INVALID_USER;

/** Resolves and checks the current customer from a verified JWT. */
@Component
@RequiredArgsConstructor
public class CurrentCustomer {
    private final CustomerRepository customers;

    /** Reads the customer UUID from the verified JWT subject. */
    private UUID subject() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    /** Loads the current customer and rejects suspended accounts. */
    public Customer active() {
        Customer customer = customers.findById(subject()).orElseThrow(() -> new BankException(INVALID_USER));
        customer.requireActive();
        return customer;
    }

    /** Returns the active customer ID after checking its current database role. */
    public UUID requireRole(Customer.Role role) {
        Customer actor = active();
        actor.requireRole(role);
        return actor.getId();
    }

    // All writes take the caller lock before account or session locks.
    /** Locks and checks the current customer before a write. */
    public Customer lockActive() {
        Customer customer = customers.findLockedById(subject()).orElseThrow(() -> new BankException(INVALID_USER));
        customer.requireActive();
        return customer;
    }

    /** Locks the current customer and checks the required role. */
    public Customer lockFor(Customer.Role role) {
        Customer actor = lockActive();
        actor.requireRole(role);
        return actor;
    }
}
