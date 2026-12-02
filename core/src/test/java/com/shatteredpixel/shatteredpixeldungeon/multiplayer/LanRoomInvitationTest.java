package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class LanRoomInvitationTest {

    private static final String TICKET = "Abcdefghijklmnopqrstuvwxyz0123456789_-ABCDEFG";

    @Test
    public void roundTripsMultipleHostAddressesAndOneUseTicket() {
        String encoded = LanRoomInvitation.create(
                Arrays.asList("192.168.1.4", "10.0.0.2", "192.168.1.4", "not-an-ip"),
                8990, TICKET);

        Assert.assertEquals("SPD-LAN-INVITE-1|192.168.1.4:8990,10.0.0.2:8990|" + TICKET, encoded);
        LanRoomInvitation.Parsed parsed = LanRoomInvitation.parse(encoded);
        Assert.assertNotNull(parsed);
        Assert.assertEquals(2, parsed.getEndpoints().size());
        Assert.assertEquals("192.168.1.4", parsed.getPreferredEndpoint().getHost());
        Assert.assertEquals(8990, parsed.getPreferredEndpoint().getPort());
        Assert.assertEquals(TICKET, parsed.getTicket());
    }

    @Test
    public void acceptsDifferentValidPortsAndTrimsOuterWhitespace() {
        LanRoomInvitation.Parsed parsed = LanRoomInvitation.parse(
                "  " + LanRoomInvitation.PREFIX + "|10.20.30.40:12345|" + TICKET + "  ");
        Assert.assertNotNull(parsed);
        Assert.assertEquals("10.20.30.40", parsed.getPreferredEndpoint().getHost());
        Assert.assertEquals(12345, parsed.getPreferredEndpoint().getPort());
    }

    @Test
    public void rejectsMalformedOrUnsupportedInvitationValues() {
        Assert.assertNull(LanRoomInvitation.parse(null));
        Assert.assertNull(LanRoomInvitation.parse(""));
        Assert.assertNull(LanRoomInvitation.parse("192.168.1.2:8990|" + TICKET));
        Assert.assertNull(LanRoomInvitation.parse(
                LanRoomInvitation.PREFIX + "|999.168.1.2:8990|" + TICKET));
        Assert.assertNull(LanRoomInvitation.parse(
                LanRoomInvitation.PREFIX + "|192.168.1.2:0|" + TICKET));
        Assert.assertNull(LanRoomInvitation.parse(
                LanRoomInvitation.PREFIX + "|192.168.1.2:65536|" + TICKET));
        Assert.assertNull(LanRoomInvitation.parse(
                LanRoomInvitation.PREFIX + "|192.168.1.2:8990|short"));
        Assert.assertNull(LanRoomInvitation.parse(
                LanRoomInvitation.PREFIX + "|192.168.1.2:8990,|" + TICKET));
    }

    @Test
    public void refusesMoreThanEightHostAddresses() {
        java.util.List<String> addresses = Arrays.asList(
                "10.0.0.1", "10.0.0.2", "10.0.0.3", "10.0.0.4",
                "10.0.0.5", "10.0.0.6", "10.0.0.7", "10.0.0.8", "10.0.0.9");
        expectFailure(addresses, 8990, TICKET, "LAN_INVITATION_TOO_MANY_ADDRESSES");
    }
    @Test
    public void refusesToCreateAnInvitationWithoutUsableAddressOrTicket() {
        expectFailure(Collections.<String>emptyList(), 8990, TICKET,
                "LAN_INVITATION_ADDRESSES_REQUIRED");
        expectFailure(Collections.singletonList("192.168.1.2"), 0, TICKET,
                "LAN_INVITATION_PORT_INVALID");
        expectFailure(Collections.singletonList("192.168.1.2"), 8990, "weak",
                "LAN_INVITATION_TICKET_INVALID");
    }

    private static void expectFailure(java.util.List<String> addresses, int port,
                                      String ticket, String expectedCode) {
        try {
            LanRoomInvitation.create(addresses, port, ticket);
            Assert.fail("invalid invitation input must be rejected");
        } catch (IllegalArgumentException expected) {
            Assert.assertEquals(expectedCode, expected.getMessage());
        }
    }
}