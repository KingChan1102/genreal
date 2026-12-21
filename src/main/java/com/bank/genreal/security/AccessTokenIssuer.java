package com.bank.genreal.security;

import com.bank.genreal.entity.Customer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Issues signed access tokens with the required identity claims. */
@Component
public class AccessTokenIssuer {
    public static final int LIFETIME_SECONDS = 600;
    private final JwtEncoder encoder;
    private final String issuer;
    private final String audience;

    /** Configures JWT issuance with the signing encoder and expected claims. */
    public AccessTokenIssuer(JwtEncoder encoder, @Value("${bank.issuer}") String issuer,
                             @Value("${bank.audience}") String audience) {
        this.encoder = encoder;
        this.issuer = issuer;
        this.audience = audience;
    }

    /** Signs a ten-minute JWT with the customer ID, role, issuer, and audience. */
    public String issue(Customer customer, Instant now) {
        var claims = JwtClaimsSet.builder()
                .subject(customer.getId().toString())
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .audience(List.of(audience))
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(now.plusSeconds(LIFETIME_SECONDS))
                .claim("role", customer.getRole().name())
                .build();
        return encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }
}
