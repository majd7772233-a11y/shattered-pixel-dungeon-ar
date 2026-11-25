package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Pattern;

/** Canonical validation and generation for Internet room identifiers. */
public final class MultiplayerRoomCode {

    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Z0-9_-]{3,32}");
    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int GENERATED_LENGTH = 8;

    private MultiplayerRoomCode() { }

    /** Trims surrounding whitespace and canonicalizes a valid ASCII code to uppercase. */
    public static String normalize(String raw) {
        if (raw == null) throw new IllegalArgumentException("INVALID_ROOM_CODE");
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!CODE_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("INVALID_ROOM_CODE");
        }
        return normalized;
    }

    public static boolean isValid(String raw) {
        try {
            normalize(raw);
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    /** Generates a readable 40-bit code, excluding visually ambiguous characters. */
    public static String generate() {
        char[] code = new char[GENERATED_LENGTH];
        for (int i = 0; i < code.length; i++) {
            code[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
        }
        return new String(code);
    }
}