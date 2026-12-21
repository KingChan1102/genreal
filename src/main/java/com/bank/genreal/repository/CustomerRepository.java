package com.bank.genreal.repository;

import com.bank.genreal.entity.Customer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

/** Loads, locks, and persists customer identities. */
public interface CustomerRepository extends Repository<Customer, UUID> {
    /** Persists a registered customer and exposes uniqueness failures immediately. */
    Customer saveAndFlush(Customer customer);

    /** Finds a customer by immutable identifier. */
    Optional<Customer> findById(UUID id);

    /** Locks a customer row to serialize posting, session, and status changes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.id = :id")
    Optional<Customer> lockById(UUID id);

    /** Locks the customer row while checking login credentials. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Customer> findByEmail(String email);
}
