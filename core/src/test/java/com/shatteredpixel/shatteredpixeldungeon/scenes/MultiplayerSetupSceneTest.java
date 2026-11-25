package com.shatteredpixel.shatteredpixeldungeon.scenes;

import org.junit.Assert;
import org.junit.Test;

public class MultiplayerSetupSceneTest {

    @Test
    public void acceptsValidIpv4AddressesIncludingBoundaries() {
        Assert.assertTrue(MultiplayerSetupScene.isValidIPv4("0.0.0.0"));
        Assert.assertTrue(MultiplayerSetupScene.isValidIPv4("192.168.1.10"));
        Assert.assertTrue(MultiplayerSetupScene.isValidIPv4("255.255.255.255"));
        Assert.assertTrue(MultiplayerSetupScene.isValidIPv4(" 192.168.1.10 "));
    }

    @Test
    public void rejectsInvalidIpv4Values() {
        Assert.assertFalse(MultiplayerSetupScene.isValidIPv4(null));
        Assert.assertFalse(MultiplayerSetupScene.isValidIPv4(""));
        Assert.assertFalse(MultiplayerSetupScene.isValidIPv4("256.1.1.1"));
        Assert.assertFalse(MultiplayerSetupScene.isValidIPv4("192.168.1"));
        Assert.assertFalse(MultiplayerSetupScene.isValidIPv4("192.168.1.1.1"));
        Assert.assertFalse(MultiplayerSetupScene.isValidIPv4("192..1.1"));
        Assert.assertFalse(MultiplayerSetupScene.isValidIPv4("192.168.0010.1"));
        Assert.assertFalse(MultiplayerSetupScene.isValidIPv4("example.local"));
        Assert.assertFalse(MultiplayerSetupScene.isValidIPv4("2001:db8::1"));
    }
}
