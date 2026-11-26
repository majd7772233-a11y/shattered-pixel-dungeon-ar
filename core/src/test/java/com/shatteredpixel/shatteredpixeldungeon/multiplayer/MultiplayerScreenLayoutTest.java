package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

public class MultiplayerScreenLayoutTest {

    private static final float DELTA = 0.001f;

    @Test
    public void contentWidthRespectsHorizontalMargins() {
        Assert.assertEquals(119f, MultiplayerScreenLayout.contentWidth(135f), DELTA);
        Assert.assertEquals(344f, MultiplayerScreenLayout.contentWidth(360f), DELTA);
    }

    @Test
    public void centeredButtonsStayInsideNarrowAndWideScreens() {
        float[] widths = {135f, 160f, 240f, 320f, 360f, 480f, 600f, 720f, 900f, 1280f};
        for (float screenWidth : widths) {
            float buttonWidth = MultiplayerScreenLayout.centeredButtonWidth(screenWidth, 190f);
            float x = MultiplayerScreenLayout.centeredX(screenWidth, buttonWidth);
            Assert.assertTrue("button starts inside viewport: " + screenWidth, x >= 0f);
            Assert.assertTrue("button ends inside viewport: " + screenWidth,
                    x + buttonWidth <= screenWidth + DELTA);
            Assert.assertTrue("button leaves a safe gutter: " + screenWidth,
                    x >= MultiplayerScreenLayout.horizontalMargin(screenWidth) - DELTA);
        }
    }

    @Test
    public void centeredButtonHonorsPreferredMaximumWidth() {
        Assert.assertEquals(119f, MultiplayerScreenLayout.centeredButtonWidth(135f, 190f), DELTA);
        Assert.assertEquals(190f, MultiplayerScreenLayout.centeredButtonWidth(360f, 190f), DELTA);
    }

    @Test
    public void roleButtonsFitWithGapAndBalancedOuterMargins() {
        float[] widths = {135f, 160f, 240f, 320f, 360f, 480f, 600f, 720f, 900f, 1280f};
        for (float screenWidth : widths) {
            float gap = 6f;
            float buttonWidth = MultiplayerScreenLayout.roleButtonWidth(screenWidth, gap);
            float left = MultiplayerScreenLayout.roleButtonX(screenWidth, gap, false);
            float right = MultiplayerScreenLayout.roleButtonX(screenWidth, gap, true);
            Assert.assertTrue(left >= 0f);
            Assert.assertTrue(left + buttonWidth + gap <= right + DELTA);
            Assert.assertTrue(right + buttonWidth <= screenWidth + DELTA);
            Assert.assertEquals(left, screenWidth - right - buttonWidth, DELTA);
        }
    }

    @Test
    public void tinyOrInvalidDimensionsNeverProduceNegativeGeometry() {
        Assert.assertTrue(MultiplayerScreenLayout.contentWidth(1f) > 0f);
        Assert.assertTrue(MultiplayerScreenLayout.centeredButtonWidth(1f, 200f) > 0f);
        Assert.assertTrue(MultiplayerScreenLayout.contentWidth(Float.NaN) > 0f);
        Assert.assertTrue(MultiplayerScreenLayout.contentWidth(Float.POSITIVE_INFINITY) > 0f);
    }
}
