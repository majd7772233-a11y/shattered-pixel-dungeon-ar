package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

public class MultiplayerTextFormattingTest {

    @Test
    public void keepsAsciiIdentifiersPrintableForRenderedBidiLayout() {
        String value = "ABCD2345:192.168.1.100:40404";
        String formatted = MultiplayerTextFormatting.leftToRight(value);
        Assert.assertEquals(value, formatted);
        Assert.assertFalse(formatted.indexOf('\u200E') >= 0);
        Assert.assertFalse(formatted.indexOf('\u200F') >= 0);
    }

    @Test
    public void keepsArabicHostNamesInTheirNaturalDirection() {
        String arabicName = "\u0627\u0644\u0645\u0636\u064a\u0641";
        Assert.assertEquals(arabicName, MultiplayerTextFormatting.leftToRight(arabicName));
    }

    @Test
    public void nullAndEmptyValuesDoNotCreateDirectionMarkers() {
        Assert.assertEquals("", MultiplayerTextFormatting.leftToRight(null));
        Assert.assertEquals("", MultiplayerTextFormatting.leftToRight(""));
    }
}
