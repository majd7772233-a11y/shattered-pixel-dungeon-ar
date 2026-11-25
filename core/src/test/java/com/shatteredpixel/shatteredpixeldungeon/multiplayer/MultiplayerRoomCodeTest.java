package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

public class MultiplayerRoomCodeTest {

    @Test
    public void trimsAndNormalizesAsciiCodesToUppercase() {
        Assert.assertEquals("ROOM_123", MultiplayerRoomCode.normalize("  room_123  "));
        Assert.assertEquals("A-B_C9", MultiplayerRoomCode.normalize("a-b_c9"));
    }

    @Test
    public void acceptsOnlyTheDocumentedAsciiCodeAlphabetAndLength() {
        Assert.assertTrue(MultiplayerRoomCode.isValid("ABC"));
        String thirtyTwo = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
        Assert.assertTrue(MultiplayerRoomCode.isValid(thirtyTwo));
        Assert.assertTrue(MultiplayerRoomCode.isValid("ABC-123_X"));
        Assert.assertFalse(MultiplayerRoomCode.isValid("AB"));
        Assert.assertFalse(MultiplayerRoomCode.isValid(thirtyTwo + "A"));
        Assert.assertFalse(MultiplayerRoomCode.isValid("BAD ROOM"));
        Assert.assertFalse(MultiplayerRoomCode.isValid("AB/CD"));
        Assert.assertFalse(MultiplayerRoomCode.isValid("ABC" + "\u00E9" + "123"));
        Assert.assertFalse(MultiplayerRoomCode.isValid(null));
    }

    @Test
    public void generatedCodesAreReadableCanonicalEightCharacterCodes() {
        String code = MultiplayerRoomCode.generate();
        Assert.assertEquals(8, code.length());
        Assert.assertTrue(MultiplayerRoomCode.isValid(code));
        Assert.assertTrue(code.matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{8}"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNullWhenNormalizing() {
        MultiplayerRoomCode.normalize(null);
    }
}