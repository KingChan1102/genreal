package com.bank.genreal.dto;

import com.bank.genreal.entity.Customer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Groups authentication request and response shapes. */
public final class Auth {
    /** Prevents instantiation of this DTO grouping class. */
    private Auth() {}

    /** Registration details supplied by a new customer. */
    public record Registration(@NotBlank @Size(max = 254) String email,
                               @NotBlank @Size(max = 100) String displayName,
                               @NotBlank @Size(min = 12, max = 72) String password) {}

    /** Credentials supplied for password authentication. */
    public record Login(@NotBlank @Size(max = 254) String email, String password) {}
    /** Opaque refresh credential supplied during rotation or logout. */
    public record Refresh(String refreshToken) {}
    /** Access and refresh credentials returned after login or rotation. */
    public record Tokens(String accessToken, String refreshToken, int expiresIn) {}

    /** Customer profile fields safe to return to an authenticated caller. */
    public record Profile(UUID id, String email, String displayName, Customer.Role role, Customer.Status status) {
        /** Maps a customer entity to the profile response without its password hash. */
        public static Profile from(Customer customer) {
            return new Profile(customer.getId(), customer.getEmail(), customer.getDisplayName(),
                    customer.getRole(), customer.getStatus());
        }
    }
}
