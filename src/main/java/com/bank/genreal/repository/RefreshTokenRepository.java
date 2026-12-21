package com.bank.genreal.repository;

import com.bank.genreal.entity.RefreshToken;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Stores and revokes hashed refresh credentials. */
public interface RefreshTokenRepository extends Repository<RefreshToken, String> {
    /** Stores the hash and expiry of a newly issued refresh token. */
    RefreshToken save(RefreshToken token);

    /** Resolves a refresh-token hash to its customer before locking that customer. */
    @Query("select t.customerId from RefreshToken t where t.tokenHash = :hash")
    Optional<UUID> findOwner(String hash);

    /** Loads a token belonging to the locked customer. */
    Optional<RefreshToken> findByTokenHashAndCustomerId(String hash, UUID customerId);

    /** Revokes every active token in one refresh-token family. */
    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.familyId = :family and t.revokedAt is null")
    void revokeFamily(UUID family, Instant now);

    /** Revokes every active refresh token belonging to a customer. */
    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.customerId = :owner and t.revokedAt is null")
    void revokeAll(UUID owner, Instant now);
}
