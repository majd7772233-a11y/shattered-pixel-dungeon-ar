package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/**
 * Pure room-lifecycle policy shared semantically with Worker mode-rules.ts.
 * This class deliberately does not execute native game actions or advance world sequence.
 */
public final class RoomAuthorityRules {

    public static final class ModeRules {
        private final String name;
        private final int minPlayers;
        private final int maxPlayers;
        private final String playerTargetPolicy;
        private final String teamPolicy;
        private final boolean friendlyFireAllowed;
        private final boolean reviveAllowed;
        private final boolean autoRespawnAllowed;
        private final boolean sharedMap;
        private final String deathBehavior;

        private ModeRules(String name, int minPlayers, int maxPlayers,
                          String playerTargetPolicy, String teamPolicy,
                          boolean friendlyFireAllowed, boolean reviveAllowed,
                          boolean autoRespawnAllowed, boolean sharedMap,
                          String deathBehavior) {
            this.name = name;
            this.minPlayers = minPlayers;
            this.maxPlayers = maxPlayers;
            this.playerTargetPolicy = playerTargetPolicy;
            this.teamPolicy = teamPolicy;
            this.friendlyFireAllowed = friendlyFireAllowed;
            this.reviveAllowed = reviveAllowed;
            this.autoRespawnAllowed = autoRespawnAllowed;
            this.sharedMap = sharedMap;
            this.deathBehavior = deathBehavior;
        }

        public String getName() { return name; }
        public int getMinPlayers() { return minPlayers; }
        public int getMaxPlayers() { return maxPlayers; }
        public String getPlayerTargetPolicy() { return playerTargetPolicy; }
        public String getTeamPolicy() { return teamPolicy; }
        public boolean isFriendlyFireAllowed() { return friendlyFireAllowed; }
        public boolean isReviveAllowed() { return reviveAllowed; }
        public boolean isAutoRespawnAllowed() { return autoRespawnAllowed; }
        public boolean isSharedMap() { return sharedMap; }
        public String getDeathBehavior() { return deathBehavior; }
    }

    private static final ModeRules COOP = new ModeRules(
            "COOP_DUNGEON", 2, 4, "DISABLED", "COOPERATIVE",
            false, true, false, true, "REVIVE_OR_GAMEOVER");
    private static final ModeRules PVP = new ModeRules(
            "PVP_ARENA", 2, 4, "FREE_FOR_ALL", "FREE_FOR_ALL",
            true, false, false, false, "SPECTATOR");
    private static final ModeRules DEATHMATCH = new ModeRules(
            "DEATHMATCH", 2, 6, "FREE_FOR_ALL", "FREE_FOR_ALL",
            true, false, true, false, "AUTO_RESPAWN");
    private static final ModeRules SURVIVAL = new ModeRules(
            "SURVIVAL", 2, 4, "DISABLED", "NONE",
            false, false, false, true, "SPECTATOR");

    private RoomAuthorityRules() {}

    public static ModeRules forMode(String mode) {
        if ("COOP_DUNGEON".equals(mode)) return COOP;
        if ("PVP_ARENA".equals(mode)) return PVP;
        if ("DEATHMATCH".equals(mode)) return DEATHMATCH;
        if ("SURVIVAL".equals(mode)) return SURVIVAL;
        return null;
    }

    public static String projectRoomStatus(String gameMode, String gameStatus,
            String storedRoomStatus, boolean roomClosed, boolean enoughPlayers,
            boolean allReady, boolean snapshotReady, boolean publisherPresent,
            boolean publisherReady) {
        if (roomClosed || "CLOSED".equals(storedRoomStatus)) return "CLOSED";
        if ("ENDED".equals(gameStatus) || "ENDED".equals(storedRoomStatus)) return "ENDED";
        if (("COOP_DUNGEON".equals(gameMode) || "SURVIVAL".equals(gameMode))
                && "PLAYING".equals(gameStatus)) {
            if ("SUSPENDED".equals(storedRoomStatus) || !publisherPresent) return "SUSPENDED";
            if ("RECOVERING".equals(storedRoomStatus) || !publisherReady) return "RECOVERING";
            return "PLAYING";
        }
        if (("COOP_DUNGEON".equals(gameMode) || "SURVIVAL".equals(gameMode))
                && "LOBBY".equals(gameStatus)) {
            return enoughPlayers && allReady && snapshotReady && publisherPresent && publisherReady
                    ? "READY" : "LOBBY";
        }
        return storedRoomStatus;
    }
}
