package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

public class MultiplayerManagerLocalLanHostBootstrapTest {

    private MultiplayerManager manager;

    @Before
    public void setUp() {
        manager = MultiplayerManager.getInstance();
        manager.endSession();
    }

    @After
    public void tearDown() {
        manager.endSession();
    }

    @Test
    public void hostPeerListenerIsInstalledBeforeLanServerCanStart() {
        RecordingLanTransport transport = new RecordingLanTransport();

        manager.configureLocalLanHost(transport, "local-host-player");

        Assert.assertNotNull("the host peer listener must be installed during preparation",
                transport.peerListener);
        Assert.assertFalse("configuration must not start the TCP server as a side effect",
                transport.serverStarted);
        transport.startServerAfterListenerCheck();
        Assert.assertTrue(transport.serverStarted);

        manager.abortLocalLanHostSetup(transport);
        Assert.assertFalse(manager.isLocalLanHost());
    }

    @Test
    public void duplicateHostPreparationIsRejectedWithoutReplacingTheFirstListener() {
        RecordingLanTransport first = new RecordingLanTransport();
        RecordingLanTransport second = new RecordingLanTransport();

        manager.configureLocalLanHost(first, "local-host-player");

        try {
            manager.configureLocalLanHost(second, "local-host-player");
            Assert.fail("only one host authority may be prepared for a Manager session");
        } catch (IllegalStateException expected) {
            Assert.assertEquals("LOCAL_ROOM_HOST_ALREADY_PREPARED", expected.getMessage());
        }

        Assert.assertNotNull(first.peerListener);
        Assert.assertNull(second.peerListener);
        manager.abortLocalLanHostSetup(first);
    }

    @Test
    public void lanHostSessionCannotStartWithoutPreparedPeerListener() {
        try {
            manager.startSession(LANTransport.LOCAL_HOST_ENDPOINT, "local-host-player",
                    new RecordingLanTransport(), true);
            Assert.fail("LAN host startup must not silently use the legacy broadcast transport path");
        } catch (IllegalStateException expected) {
            Assert.assertEquals("LOCAL_ROOM_HOST_ADAPTER_REQUIRED", expected.getMessage());
        }
        Assert.assertEquals(MultiplayerManager.SessionState.DISCONNECTED, manager.getSessionState());
        Assert.assertFalse(manager.isMultiplayerActive());
    }

    @Test
    public void nativeMoveCompletionProofRequiresTheExactOriginalActionAndDestination() {
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero hero =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero();
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move original =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(73);
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move replacement =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(73);
        hero.curAction = original;
        hero.pos = 73;

        Assert.assertTrue(MultiplayerManager.matchesLocalLanNativeMoveCompletionAction(
                hero, original, original, 73));
        Assert.assertFalse(MultiplayerManager.matchesLocalLanNativeMoveCompletionAction(
                hero, replacement, original, 73));
        Assert.assertFalse(MultiplayerManager.matchesLocalLanNativeMoveCompletionAction(
                hero, original, original, 72));
        hero.pos = 72;
        Assert.assertFalse(MultiplayerManager.matchesLocalLanNativeMoveCompletionAction(
                hero, original, original, 73));
    }

    @Test
    public void lanHostPreparationResetsAnEarlierInternetModeToSupportedCoop() {
        manager.setGameMode(new PvPMode());
        Assert.assertEquals("PVP_ARENA", manager.getGameMode().getModeName());

        RecordingLanTransport transport = new RecordingLanTransport();
        manager.configureLocalLanHost(transport, "local-host-player");

        Assert.assertEquals("COOP_DUNGEON", manager.getGameMode().getModeName());
        manager.abortLocalLanHostSetup(transport);
    }

    @Test
    public void guestInvitationPreparationResetsAnEarlierInternetModeToSupportedCoop() {
        manager.setGameMode(new DeathmatchMode());
        Assert.assertEquals("DEATHMATCH", manager.getGameMode().getModeName());

        manager.configureLocalLanGuestInvitationTicket(
                "Abcdefghijklmnopqrstuvwxyz0123456789_-ABCDEFG");

        Assert.assertEquals("COOP_DUNGEON", manager.getGameMode().getModeName());
    }
    private static final class RecordingLanTransport extends LANTransport {
        PeerListener peerListener;
        boolean serverStarted;

        @Override
        public void setPeerListener(PeerListener listener) {
            if (serverStarted) throw new IllegalStateException("LAN_PEER_LISTENER_MUST_BE_SET_BEFORE_START");
            if (listener == null) throw new IllegalArgumentException("LAN_PEER_LISTENER_REQUIRED");
            peerListener = listener;
        }

        void startServerAfterListenerCheck() {
            if (peerListener == null) throw new IllegalStateException("LAN_PEER_LISTENER_REQUIRED");
            serverStarted = true;
        }
    }
}