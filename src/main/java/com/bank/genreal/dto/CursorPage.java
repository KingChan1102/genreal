package com.bank.genreal.dto;

import com.bank.genreal.exception.BankException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static com.bank.genreal.exception.BankException.Code.*;

/** Carries one page of results and the cursor for the next page. */
public record CursorPage<T>(List<T> items, String nextCursor) {
    /** Timestamp and UUID identify the last row of a page. */
    public record Key(Instant time, UUID id) {
        /** Encodes an ordering key as a timestamp and UUID cursor. */
        @Override
        public String toString() {
            return time + "_" + id;
        }
    }

    /** Validates the page size and parses an optional opaque cursor. */
    public static Key parse(String cursor, int limit) {
        BankException.require(limit >= 1 && limit <= 100, INVALID_LIMIT);
        if (cursor == null) return new Key(Instant.parse("9999-12-31T00:00:00Z"), new UUID(0, 0));
        String[] parts = cursor.split("_", 2);
        BankException.require(parts.length == 2, INVALID_CURSOR);
        try {
            return new Key(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (java.time.DateTimeException | IllegalArgumentException invalid) {
            throw new BankException(INVALID_CURSOR);
        }
    }

    /** Maps one page of entities and derives the next cursor when more rows exist. */
    public static <E, T> CursorPage<T> from(List<E> rows, int limit, Function<E, Key> key, Function<E, T> map) {
        String next = rows.size() > limit ? key.apply(rows.get(limit - 1)).toString() : null;
        return new CursorPage<>(rows.stream().limit(limit).map(map).toList(), next);
    }
}
