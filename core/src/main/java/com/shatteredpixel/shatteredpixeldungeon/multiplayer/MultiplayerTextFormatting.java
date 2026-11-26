package com.shatteredpixel.shatteredpixeldungeon.multiplayer;



/**
 * Keeps protocol-like values free of explicit bidi controls in rendered UI.
 * RenderedTextBlock resolves the direction of mixed Arabic/ASCII runs itself.
 * Injecting LRM characters here makes the pixel font draw replacement glyphs.
 */
public final class MultiplayerTextFormatting {

    private MultiplayerTextFormatting() {
    }

    public static String leftToRight(String value) {
        return value == null ? "" : value;
    }
}
