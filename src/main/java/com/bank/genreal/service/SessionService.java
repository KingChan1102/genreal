package com.bank.genreal.service;

import com.bank.genreal.common.Digests;
import com.bank.genreal.dto.Auth.Tokens;
import com.bank.genreal.entity.Customer;
import com.bank.genreal.entity.RefreshToken;
import com.bank.genreal.exception.BankException;
import com.bank.genreal.repository.CustomerRepository;
import com.bank.genreal.repository.RefreshTokenRepository;
import com.bank.genreal.security.AccessTokenIssuer;
import com.bank.genreal.security.CurrentCustomer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static com.bank.genreal.exception.BankException.Code.INVALID_REFRESH;

/** Manages refresh-token issuance, rotation, replay detection, and logout. */
@Service
@RequiredArgsConstructor
public class SessionService {
    private final CustomerRepository customers;
    private final RefreshTokenRepository tokens;
    private final CurrentCustomer current;
    private final AccessTokenIssuer accessTokens;
    private final AuditService audit;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    /** Creates a new seven-day refresh-token family after login. */
    Tokens start(Customer user) {
        return issue(user, UUID.randomUUID(), clock.instant().plus(Duration.ofDays(7)));
    }

    /** Stores a new random refresh-token hash and issues a short-lived access token. */
    private Tokens issue(Customer user, UUID family, Instant expiresAt) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(Digests.sha256(raw), user.getId(), family, expiresAt));
        return new Tokens(accessTokens.issue(user, clock.instant()), raw, AccessTokenIssuer.LIFETIME_SECONDS);
    }

    /** Serializes refresh attempts, revokes the old family tokens, and issues a replacement. */
    // A replay must commit the revocation even though the caller receives a denial.
    @Transactional(noRollbackFor = BankException.class)
    public Tokens rotate(String raw) {
        String hash = hashToken(raw);
        UUID owner = tokens.findOwner(hash).orElseThrow(SessionService::invalid);
        Customer user = customers.findLockedById(owner).orElseThrow(SessionService::invalid);
        // Read the token state only after serializing with logout, suspension and other rotations.
        RefreshToken token = tokens.findByTokenHashAndCustomerId(hash, owner).orElseThrow(SessionService::invalid);
        Instant now = clock.instant();
        boolean valid = token.validAt(now) && user.isActive();
        tokens.revokeFamily(token.getFamilyId(), now);
        if (!valid) {
            audit.record(owner, "REFRESH_DENIED", token.getFamilyId());
            throw invalid();
        }
        audit.record(owner, "REFRESH", token.getFamilyId());
        return issue(user, token.getFamilyId(), token.getExpiresAt());
    }

    /** Revokes the authenticated customerâ€™s supplied refresh-token family. */
    @Transactional
    public void logout(String raw) {
        UUID owner = current.lockActive().getId();
        var token = tokens.findByTokenHashAndCustomerId(hashToken(raw), owner).orElseThrow(SessionService::invalid);
        tokens.revokeFamily(token.getFamilyId(), clock.instant());
        audit.record(owner, "LOGOUT", token.getFamilyId());
    }

    /** Checks refresh-token shape and hashes its raw value for lookup. */
    private static String hashToken(String raw) {
        if (raw == null || raw.length() != 43) throw invalid();
        return Digests.sha256(raw);
    }

    /** Creates the standard invalid-refresh error. */
    private static BankException invalid() {
        return new BankException(INVALID_REFRESH);
    }
}
