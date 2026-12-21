package com.bank.genreal.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Provides a stable digest for tokens and idempotency requests. */
public final class Digests {
    /** Prevents instantiation of this static utility class. */
    private Digests() {}

    /** Returns the lowercase hexadecimal SHA-256 digest of the UTF-8 input. */
    public static String sha256(String input) {
        try {
            byte[] data = input.getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
