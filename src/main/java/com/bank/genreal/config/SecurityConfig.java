package com.bank.genreal.config;

import java.nio.file.*;
import java.security.*;
import java.security.interfaces.*;
import java.time.*;
import java.util.*;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

/** Configures password hashing, JWT signing, JWT validation, and route security. */
@Configuration
class SecurityConfig {
    /** Provides one UTC clock for token expiry and rate limiting. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Configures the BCrypt encoder used to hash and verify passwords. */
    @Bean
    BCryptPasswordEncoder passwords() {
        return new BCryptPasswordEncoder(12);
    }

    /** Loads the RSA signing key and matching public key from the configured PKCS#12 store. */
    @Bean
    RSAKeyPair signingKey(@Value("${bank.key-store}") String path,
                          @Value("${bank.key-password}") String password) throws Exception {
        var store = KeyStore.getInstance("PKCS12");
        try (var stream = Files.newInputStream(Path.of(path))) {
            store.load(stream, password.toCharArray());
        }
        return new RSAKeyPair((RSAPublicKey) store.getCertificate("bank").getPublicKey(),
                (RSAPrivateKey) store.getKey("bank", password.toCharArray()));
    }

    /** Keeps the matching public verification and private signing keys together. */
    record RSAKeyPair(RSAPublicKey verify, RSAPrivateKey sign) {}

    /** Creates the JWT encoder that signs tokens with the local private key. */
    @Bean
    JwtEncoder encoder(RSAKeyPair pair) {
        var key = new com.nimbusds.jose.jwk.RSAKey.Builder(pair.verify())
                .privateKey(pair.sign()).keyID("bank").build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    /** Creates a decoder that validates JWT signature, issuer, audience, and time claims. */
    @Bean
    JwtDecoder decoder(RSAKeyPair pair, @Value("${bank.issuer}") String issuer,
                       @Value("${bank.audience}") String audience) {
        var decoder = NimbusJwtDecoder.withPublicKey(pair.verify()).build();
        OAuth2TokenValidator<Jwt> claims = token ->
            token.getExpiresAt() != null && token.getAudience() != null && token.getAudience().contains(audience)
                && token.getSubject() != null
                && token.getSubject().matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")
            ? OAuth2TokenValidatorResult.success()
            : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer), claims));
        return decoder;
    }

    /** Defines public authentication and health routes, then requires JWT authentication elsewhere. */
    @Bean
    SecurityFilterChain routes(HttpSecurity http) throws Exception {
        return http.csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/actuator/health", "/api/v1/auth/register", "/api/v1/auth/login",
                                 "/api/v1/auth/refresh", "/error").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(jwt -> {})).build();
    }
}
