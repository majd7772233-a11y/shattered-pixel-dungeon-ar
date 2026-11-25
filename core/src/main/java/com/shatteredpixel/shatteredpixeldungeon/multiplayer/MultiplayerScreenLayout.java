package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/**
 * Small, display-independent layout rules shared by multiplayer setup scenes.
 *
 * PixelScene uses a virtual display size; these helpers keep controls inside
 * that viewport instead of assuming a fixed 135+ pixel width.
 */
public final class MultiplayerScreenLayout {

    private static final float DEFAULT_MARGIN = 8f;

    private MultiplayerScreenLayout() {
    }

    private static float safeWidth(float screenWidth) {
        if (Float.isNaN(screenWidth) || Float.isInfinite(screenWidth)) return 1f;
        return Math.max(1f, screenWidth);
    }

    public static float horizontalMargin(float screenWidth) {
        float width = safeWidth(screenWidth);
        return Math.min(DEFAULT_MARGIN, Math.max(0f, (width - 1f) / 2f));
    }

    public static float contentWidth(float screenWidth) {
        float width = safeWidth(screenWidth);
        return Math.max(1f, width - 2f * horizontalMargin(width));
    }

    public static float centeredButtonWidth(float screenWidth, float preferredWidth) {
        float preferred = Float.isNaN(preferredWidth) || Float.isInfinite(preferredWidth)
                ? 1f : Math.max(1f, preferredWidth);
        return Math.min(preferred, contentWidth(screenWidth));
    }

    public static float centeredX(float screenWidth, float elementWidth) {
        float width = safeWidth(screenWidth);
        float content = contentWidth(width);
        float actual = Math.min(Math.max(1f, elementWidth), content);
        return horizontalMargin(width) + (content - actual) / 2f;
    }

    public static float roleButtonWidth(float screenWidth, float gap) {
        float safeGap = Float.isNaN(gap) || Float.isInfinite(gap) ? 0f : Math.max(0f, gap);
        float content = contentWidth(screenWidth);
        return Math.max(1f, (content - Math.min(safeGap, content - 1f)) / 2f);
    }

    public static float roleButtonX(float screenWidth, float gap, boolean right) {
        float width = safeWidth(screenWidth);
        float margin = horizontalMargin(width);
        float buttonWidth = roleButtonWidth(width, gap);
        return right ? width - margin - buttonWidth : margin;
    }
}
