package com.bank.genreal.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Stores a hashed refresh credential and its revocation state. */
@Entity
@Table(name = "refresh_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {
    @Id
    private String tokenHash;
    private UUID customerId;
    private UUID familyId;
    private Instant expiresAt;
    private Instant revokedAt;

    /** Creates a stored refresh-token record from its hash, owner, family, and expiry. */
    public RefreshToken(String hash, UUID customerId, UUID familyId, Instant expiresAt) {
        this.tokenHash = hash;
        this.customerId = customerId;
        this.familyId = familyId;
        this.expiresAt = expiresAt;
    }

    /** Reports whether this token is unrevoked and unexpired at the given instant. */
    public boolean validAt(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now);
    }
}
