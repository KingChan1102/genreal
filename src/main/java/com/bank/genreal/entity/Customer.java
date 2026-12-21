package com.bank.genreal.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

import static com.bank.genreal.exception.BankException.require;
import static com.bank.genreal.exception.BankException.Code.*;

/** Models a customer identity, role, and operational status. */
@Entity
@Table(name = "customers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Customer {
    public enum Role { CUSTOMER, ADMIN }
    public enum Status { ACTIVE, SUSPENDED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(updatable = false)
    private String email;
    @Column(updatable = false)
    private String displayName;
    @Column(updatable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(insertable = false, updatable = false)
    private Role role = Role.CUSTOMER;

    @Enumerated(EnumType.STRING)
    @Column(insertable = false)
    private Status status = Status.ACTIVE;

    /** Creates a new customer with credentials already hashed by the authentication service. */
    public Customer(String email, String displayName, String passwordHash) {
        this.email = email;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
    }

    /** Reports whether the customer may use protected operations. */
    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    /** Rejects a suspended customer. */
    public void requireActive() {
        require(isActive(), CUSTOMER_SUSPENDED);
    }

    /** Checks that an active customer has the required role. */
    public void requireRole(Role required) {
        requireActive();
        require(role == required, ACCESS_DENIED);
    }

    /** Updates a customerâ€™s status while protecting administrator records. */
    public void changeStatus(Status next) {
        require(role == Role.CUSTOMER, NOT_FOUND);
        require(next != null, INVALID_STATUS);
        status = next;
    }
}
