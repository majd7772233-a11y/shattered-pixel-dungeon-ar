package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/**
 * Keeps protocol-like ASCII values readable when embedded in Arabic UI text.
 * The markers affect visual direction only; they are never part of stored values.
 */
public final class MultiplayerTextFormatting {

    private static final char LEFT_TO_RIGHT_MARK = '\u200E';

    private MultiplayerTextFormatting() {
    }

    public static String leftToRight(String value) {
        if (value == null || value.isEmpty()) return "";
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) > 0x7E) return value;
        }
        return LEFT_TO_RIGHT_MARK + value + LEFT_TO_RIGHT_MARK;
    }
}
