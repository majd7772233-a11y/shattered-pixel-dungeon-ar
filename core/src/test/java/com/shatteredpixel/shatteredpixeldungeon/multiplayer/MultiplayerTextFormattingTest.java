package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

public class MultiplayerTextFormattingTest {

    @Test
    public void wrapsRoomCodesAndAddressesWithLeftToRightMarks() {
        String value = "ABCD2345";
        String formatted = MultiplayerTextFormatting.leftToRight(value);
        Assert.assertEquals('\u200E', formatted.charAt(0));
        Assert.assertEquals(value, formatted.substring(1, formatted.length() - 1));
        Assert.assertEquals('\u200E', formatted.charAt(formatted.length() - 1));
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
