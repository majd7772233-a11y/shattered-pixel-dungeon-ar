package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.watabou.noosa.Game;
import com.watabou.utils.Callback;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public class MultiplayerManager implements TransportCallback {
   private static final ScheduledExecutorService SESSION_SCHEDULER = Executors.newSingleThreadScheduledExecutor(runnable -> {
      Thread thread = new Thread(runnable, "spd-multiplayer-session-timeouts");
      thread.setDaemon(true);
      return thread;
   });
   private static final long DEFAULT_SESSION_HANDSHAKE_TIMEOUT_MS = 15000L;
   private static final long DEFAULT_ROOM_OPERATION_TIMEOUT_MS = 12000L;
   private static final long LOCAL_LAN_NATIVE_MOVE_RESPONSE_TIMEOUT_MS = 15000L;
   private static final long DEFAULT_RECONNECT_BASE_DELAY_MS = 250L;
   private static final int DEFAULT_MAX_RECONNECT_ATTEMPTS = 3;
   private static MultiplayerManager instance;
   private volatile PendingLocalLanNativeMove pendingLocalLanNativeMove;
   private volatile PendingLocalLanHostNativeMove pendingLocalLanHostNativeMove;
   private volatile long completedLocalLanHostNativeMoveGeneration = -1L;
   private volatile int completedLocalLanHostNativeMoveDestination = -1;
   private volatile HeroAction.Move completedLocalLanHostNativeMoveAction;
   /** One-use permission to let native Hero.actMove finish after the authority reached its target. */
   private volatile long completedLocalLanNativeMoveGeneration = -1L;
   private volatile int completedLocalLanNativeMoveDestination = -1;
   private volatile HeroAction.Move completedLocalLanNativeMoveAction;
   private volatile boolean isMultiplayerActive = false;
   private volatile boolean levelPublisher = false;
   private volatile String levelPublisherId;
   private volatile long levelPublisherTerm = -1L;
   private volatile long publisherRebaseSentTerm = -1L;
   private final Map<String, Long> publisherRebaseRequests = new ConcurrentHashMap();
   private volatile boolean floorTransitionPending = false;
   private volatile boolean resolvingAuthorityCombat = false;
   private volatile String authorityCombatRequestId;
   private String roomCode;
   private volatile String localPlayerId;
   private volatile String sessionToken;
   private volatile boolean reconnectHandshakePending = false;
   private volatile boolean initialSessionHandshakePending = false;
   private volatile long lastSequence = 0L;
   private volatile long lastResyncRequestedSequence = -1L;
   private String lastPublishedLevelKey;
   private long nativeWorldTurnCounter;
   private Long authoritativeSeed;
   private String pendingUnblessedAnkhBeforeHeroStateJson;
   private String pendingUnblessedAnkhBeforeBuffsJson;
   private volatile String pendingDeathmatchRespawnTicket;
   private volatile String pendingDeathmatchRespawnRequestId;
   private volatile String pendingDeathmatchRespawnBeforeHeroStateJson;
   private volatile int pendingDeathmatchRespawnBeforePos = -1;
   private int pendingUnblessedAnkhDepth = -1;
   private int pendingUnblessedAnkhBranch = -1;
   private boolean pendingUnblessedAnkhWasLevelLocked;
   private volatile NetworkTransport activeTransport;
   private volatile RoomAuthorityCommandPort roomAuthorityCommandPort;
   /** Ticket is accepted out-of-band and is never copied into a NetworkMessage. */
   private volatile String localLanGuestInvitationTicket;
   /** Memory-only lobby credential retained across an unexpected LAN transport loss. */
   private volatile String localLanGuestResumeCredential;
   private volatile String localLanGuestResumePlayerId;
   private volatile boolean localLanClearResumeAfterLeave;
   /** The LAN HELLO identity remains stable even after the authority assigns a room player ID. */
   private volatile String localLanTransportPlayerId;
   private volatile LocalRoomPeerClientSession localLanPeerSession;
   /** Prevents a verified inner delivery from being mistaken for a raw transport message. */
   private boolean localLanProcessingVerifiedDelivery;
   /** Temporary diagnostic for the Host MOVE Render finalizer regression. */
   private volatile String localLanNativeHostMoveFinalizerDiagnostic = "not-entered";
   /** Prepared before the TCP listener starts so no accepted socket can bypass the room adapter. */
   private volatile LANTransport localLanHostTransport;
   private volatile SPDNativeRoomAuthorityPort localLanHostNativePort;
   private volatile LocalRoomAuthority localLanHostAuthority;
   private volatile LANLocalRoomAuthorityPeerListener localLanHostPeerListener;
   private volatile LocalRoomAuthorityCommandPort localLanHostCommandPort;
   private Supplier<InternetTransport> internetTransportFactory = InternetTransport::new;
   private GameMode currentGameMode = new CoopMode();
   private boolean authoritativeGameModeResolved;
   private volatile String matchResultJson;
   private boolean matchResultPresented;
   private volatile SessionState sessionState;
   private volatile String sessionError;
   private volatile int roomLifecycleVersion;
   private volatile boolean roomLifecycleSession;
   private volatile boolean createRoomOnConnect;
   private volatile boolean roomMembership;
   private volatile String roomOwnerId;
   private volatile String roomStatus;
   private volatile String roomLifecycleError;
   private volatile int roomMemberCount;
   private volatile int roomMaxPlayers;
   private volatile boolean roomAllReady;
   private volatile boolean roomSnapshotReady;
   private volatile boolean localRoomReady;
   private volatile long roomSequence;
   private volatile long roomSeed;
   private final Map<String, MessageType> pendingRoomOperations;
   private final Map<String, Boolean> acknowledgedRoomOperations = new ConcurrentHashMap<>();
   private final Map<String, String> pendingRoomHeroClassSelections = new ConcurrentHashMap<>();
   private volatile String requestedRoomHeroClass;
   private final Map<String, ScheduledFuture<?>> pendingRoomOperationTimeouts = new ConcurrentHashMap<>();
   private volatile long sessionGeneration;
   private volatile ScheduledFuture<?> sessionHandshakeTimeoutTask;
   private volatile ScheduledFuture<?> reconnectRetryTask;
   private volatile int reconnectAttemptCount;
   private volatile long sessionHandshakeTimeoutMs = DEFAULT_SESSION_HANDSHAKE_TIMEOUT_MS;
   private volatile long roomOperationTimeoutMs = DEFAULT_ROOM_OPERATION_TIMEOUT_MS;
   private volatile long reconnectBaseDelayMs = DEFAULT_RECONNECT_BASE_DELAY_MS;
   private volatile int maxReconnectAttempts = DEFAULT_MAX_RECONNECT_ATTEMPTS;
   private volatile boolean networkAvailable = true;
   private volatile boolean appInForeground = true;
   private final Map<String, RemotePlayer> remotePlayers;
   private final Map<String, NetworkMessage> pendingActions;
   private final Map<Integer, String> actorToServerEntityId;
   private final Map<String, Integer> serverEntityIdToActor;

   private static final class PendingLocalLanNativeMove {
      final String requestId;
      final long sessionGeneration;
      final String expectedPlayerId;
      final long expectedSequence;
      final long expectedRunSeed;
      final long expectedLevelSeed;
      final int expectedDepth;
      final int expectedBranch;
      final String expectedPublisherId;
      final long expectedPublisherTerm;
      final int sourcePosition;
      final int targetPosition;
      final int actionDestination;
      final HeroAction.Move originalAction;
      final Level level;
      volatile boolean stalled;
      volatile boolean acceptedReceiptReceived;
      volatile boolean snapshotApplied;
      volatile ScheduledFuture<?> timeoutTask;

      PendingLocalLanNativeMove(String requestId, long sessionGeneration, String expectedPlayerId,
                                long expectedSequence, long expectedRunSeed,
                                long expectedLevelSeed, int expectedDepth, int expectedBranch,
                                String expectedPublisherId, long expectedPublisherTerm,
                                int sourcePosition, int targetPosition, int actionDestination,
                                HeroAction.Move originalAction, Level level) {
         this.requestId = requestId;
         this.sessionGeneration = sessionGeneration;
         this.expectedPlayerId = expectedPlayerId;
         this.expectedSequence = expectedSequence;
         this.expectedRunSeed = expectedRunSeed;
         this.expectedLevelSeed = expectedLevelSeed;
         this.expectedDepth = expectedDepth;
         this.expectedBranch = expectedBranch;
         this.expectedPublisherId = expectedPublisherId;
         this.expectedPublisherTerm = expectedPublisherTerm;
         this.sourcePosition = sourcePosition;
         this.targetPosition = targetPosition;
         this.actionDestination = actionDestination;
         this.originalAction = originalAction;
         this.level = level;
      }
   }
    static final class PendingLocalLanHostNativeMove {
       final String requestId;
       final long sessionGeneration;
       final String playerId;
       final int sourcePosition;
       final int targetPosition;
       final int actionDestination;
       final HeroAction.Move action;
       final Hero actor;
       final Level level;
       volatile NativeMoveTransaction.Request request;
       volatile boolean stalled;
       volatile ScheduledFuture<?> timeoutTask;

       PendingLocalLanHostNativeMove(String requestId, long sessionGeneration, String playerId,
                                     int sourcePosition, int targetPosition, int actionDestination,
                                     HeroAction.Move action, Hero actor, Level level) {
          this.requestId = requestId;
          this.sessionGeneration = sessionGeneration;
          this.playerId = playerId;
          this.sourcePosition = sourcePosition;
          this.targetPosition = targetPosition;
          this.actionDestination = actionDestination;
          this.action = action;
          this.actor = actor;
          this.level = level;
       }
    }
private MultiplayerManager() {
      this.sessionState = MultiplayerManager.SessionState.DISCONNECTED;
      this.createRoomOnConnect = true;
      this.roomStatus = "LOBBY";
      this.pendingRoomOperations = new ConcurrentHashMap();
      this.remotePlayers = new ConcurrentHashMap();
      this.pendingActions = new ConcurrentHashMap();
      this.actorToServerEntityId = new ConcurrentHashMap();
      this.serverEntityIdToActor = new ConcurrentHashMap();
   }

   public static synchronized MultiplayerManager getInstance() {
      if (instance == null) {
         instance = new MultiplayerManager();
      }

      return instance;
   }

   /** Local selection is allowed only before the server has fixed this session's mode. */
   public synchronized void setGameMode(GameMode mode) {
      if (mode == null) return;
      if (this.authoritativeGameModeResolved && this.currentGameMode != null
            && !this.currentGameMode.getModeName().equals(mode.getModeName())) return;
      this.currentGameMode = mode;
   }

   public synchronized GameMode getGameMode() {
      return this.currentGameMode;
   }

   private static GameMode gameModeForName(String modeName) {
      if ("COOP_DUNGEON".equals(modeName)) return new CoopMode();
      if ("PVP_ARENA".equals(modeName)) return new PvPMode();
      if ("DEATHMATCH".equals(modeName)) return new DeathmatchMode();
      if ("SURVIVAL".equals(modeName)) return new SurvivalMode();
      return null;
   }

   public synchronized boolean isSupportedAuthoritativeGameMode(String modeName) {
      return gameModeForName(modeName) != null;
   }

   /** Preflight a server-provided mode without mutating the current session. */
   public synchronized boolean canApplyAuthoritativeGameMode(String modeName) {
      GameMode requested = gameModeForName(modeName);
      if (requested == null) return false;
      return !this.authoritativeGameModeResolved || this.currentGameMode != null
            && requested.getModeName().equals(this.currentGameMode.getModeName());
   }

   /** Resolve the room mode once from server state; later mode drift is a protocol error. */
   public synchronized boolean applyAuthoritativeGameMode(String modeName) {
      GameMode requested = gameModeForName(modeName);
      if (requested == null) return false;
      if (this.authoritativeGameModeResolved) {
         return this.currentGameMode != null
               && requested.getModeName().equals(this.currentGameMode.getModeName());
      }
      this.currentGameMode = requested;
      this.authoritativeGameModeResolved = true;
      return true;
   }

   /** Returns the validated, server-authored terminal result for the current match, if any. */
   public String getMatchResultJson() { return this.matchResultJson; }

   public boolean isMatchEnded() {
      return this.matchResultJson != null || this.sessionState == SessionState.ENDED;
   }

   /** Claims the one-time Survival result presentation after the result has been validated. */
   public synchronized boolean claimMatchResultPresentation() {
      if (this.matchResultJson == null || this.matchResultPresented
            || this.currentGameMode == null || !"SURVIVAL".equals(this.currentGameMode.getModeName())) {
         return false;
      }
      this.matchResultPresented = true;
      return true;
   }

   private static boolean isValidSurvivalMatchEndResult(JsonValue result) {
      if (result == null || !result.isObject()) return false;
      String reason = jsonString(result.get("reason"));
      String winnerId = jsonString(result.get("winnerId"));
      String tieBreak = jsonString(result.get("tieBreak"));
      JsonValue draw = result.get("draw");
      JsonValue scoreLimit = result.get("scoreLimit");
      int maxDepth = jsonNonNegativeInt(result.get("maxDepth"));
      int totalMobs = jsonNonNegativeInt(result.get("totalMobsDefeated"));
      JsonValue scores = result.get("scores");
      if (!("ALL_PLAYERS_ELIMINATED".equals(reason) || "DEPTH_LIMIT_REACHED".equals(reason))
            || winnerId == null || winnerId.isEmpty()
            || !"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC".equals(tieBreak)
            || draw == null || !draw.isBoolean() || draw.asBoolean()
            || scoreLimit == null || !scoreLimit.isNull()
            || maxDepth < 1 || maxDepth > 100 || totalMobs < 0
            || scores == null || !scores.isArray() || scores.size < 2 || scores.size > 4) return false;

      java.util.HashSet<String> playerIds = new java.util.HashSet<>();
      String firstPlayerId = null;
      String previousPlayerId = null;
      int previousScore = Integer.MAX_VALUE;
      int previousDeaths = -1;
      int aliveCount = 0;
      long totalKills = 0L;
      for (JsonValue row = scores.child; row != null; row = row.next) {
         if (!row.isObject()) return false;
         String playerId = jsonString(row.get("playerId"));
         int kills = jsonNonNegativeInt(row.get("kills"));
         int deaths = jsonNonNegativeInt(row.get("deaths"));
         int score = jsonNonNegativeInt(row.get("score"));
         String state = jsonString(row.get("state"));
         if (playerId == null || playerId.isEmpty() || playerId.length() > 128
               || !playerIds.add(playerId) || kills < 0 || deaths < 0 || score != kills) return false;
         if ("ALL_PLAYERS_ELIMINATED".equals(reason)) {
            if (!("SPECTATOR".equals(state) || "LEFT".equals(state))) return false;
         } else if (!("ALIVE".equals(state) || "SPECTATOR".equals(state) || "LEFT".equals(state))) {
            return false;
         }
         if ("ALIVE".equals(state)) aliveCount++;
         if (firstPlayerId == null) firstPlayerId = playerId;
         if (previousPlayerId != null) {
            boolean outOfOrder = score > previousScore
                  || score == previousScore && deaths < previousDeaths
                  || score == previousScore && deaths == previousDeaths && playerId.compareTo(previousPlayerId) < 0;
            if (outOfOrder) return false;
         }
         previousPlayerId = playerId;
         previousScore = score;
         previousDeaths = deaths;
         totalKills += kills;
         if (totalKills > Integer.MAX_VALUE) return false;
      }
      if (!winnerId.equals(firstPlayerId) || totalKills != totalMobs) return false;
      if ("ALL_PLAYERS_ELIMINATED".equals(reason)) return aliveCount == 0;
      return maxDepth == 100 && aliveCount > 0;
   }
   /** Validates the complete competitive result without mutating session state. */
   public synchronized boolean isValidMatchEndResult(String resultJson) {
      return isValidMatchEndResult(resultJson, this.currentGameMode == null ? null : this.currentGameMode.getModeName());
   }

   /** Validates against a server-authored mode before that mode is committed locally. */
   public synchronized boolean isValidMatchEndResult(String resultJson, String expectedMode) {
      if (resultJson == null || resultJson.isEmpty() || expectedMode == null) return false;
      try {
         JsonValue result = new JsonReader().parse(resultJson);
         if (result == null || !result.isObject()) return false;
         String mode = jsonString(result.get("gameMode"));
         if ("SURVIVAL".equals(expectedMode)) {
            if (!"SURVIVAL".equals(mode)
                  || this.authoritativeGameModeResolved && (this.currentGameMode == null
                     || !"SURVIVAL".equals(this.currentGameMode.getModeName()))) return false;
            String normalizedSurvivalResult = result.toString();
            return (this.matchResultJson == null || this.matchResultJson.equals(normalizedSurvivalResult))
                  && isValidSurvivalMatchEndResult(result);
         }
         if (!canApplyAuthoritativeGameMode(expectedMode)) return false;
         String reason = jsonString(result.get("reason"));
         String tieBreak = jsonString(result.get("tieBreak"));
         JsonValue winnerValue = result.get("winnerId");
         String winnerId = winnerValue == null || winnerValue.isNull() ? null : jsonString(winnerValue);
         JsonValue drawValue = result.get("draw");
         JsonValue scoreLimitValue = result.get("scoreLimit");
         JsonValue scores = result.get("scores");
         if (!("DEATHMATCH".equals(mode) || "PVP_ARENA".equals(mode))
               || !mode.equals(expectedMode)
               || !"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC".equals(tieBreak)
               || winnerValue == null || drawValue == null || !drawValue.isBoolean()
               || !(winnerValue.isNull() || winnerId != null && !winnerId.isEmpty())
               || scores == null || !scores.isArray() || scores.size < 2
               || scores.size > ("DEATHMATCH".equals(mode) ? 6 : 4)) return false;
         String normalized = result.toString();
         if (this.matchResultJson != null && !this.matchResultJson.equals(normalized)) return false;
         boolean draw = drawValue.asBoolean();
         if ("DEATHMATCH".equals(mode)) {
            if (!"KILL_LIMIT_REACHED".equals(reason) || draw || winnerId == null
                  || scoreLimitValue == null || !scoreLimitValue.isNumber() || scoreLimitValue.asDouble() != 10d) return false;
         } else {
            if (scoreLimitValue == null || !scoreLimitValue.isNull()) return false;
            if ("LAST_PLAYER_STANDING".equals(reason)) {
               if (draw || winnerId == null) return false;
            } else if ("ALL_PLAYERS_ELIMINATED".equals(reason)) {
               if (!draw || winnerId != null) return false;
            } else return false;
         }
         java.util.HashSet<String> playerIds = new java.util.HashSet<>();
         int aliveCount = 0;
         boolean winnerFound = false;
         boolean winnerReachedLimit = false;
         for (JsonValue row = scores.child; row != null; row = row.next) {
            if (!row.isObject()) return false;
            String playerId = jsonString(row.get("playerId"));
            int kills = jsonNonNegativeInt(row.get("kills"));
            int deaths = jsonNonNegativeInt(row.get("deaths"));
            int score = jsonNonNegativeInt(row.get("score"));
            String state = jsonString(row.get("state"));
            if (playerId == null || playerId.isEmpty() || !playerIds.add(playerId)
                  || kills < 0 || deaths < 0 || score < 0
                  || !("ALIVE".equals(state) || "SPECTATOR".equals(state)
                     || "RESPAWNING".equals(state) || "DEAD".equals(state) || "LEFT".equals(state))) return false;
            if ("ALIVE".equals(state)) aliveCount++;
            if (playerId.equals(winnerId)) { winnerFound = true; winnerReachedLimit = kills >= 10; }
         }
         if ("DEATHMATCH".equals(mode)) return winnerFound && winnerReachedLimit;
         if ("LAST_PLAYER_STANDING".equals(reason)) return winnerFound && aliveCount == 1;
         return aliveCount == 0;
      } catch (RuntimeException invalidResult) { return false; }
   }

   /** Applies a validated terminal result only after its sequenced event has been committed. */
   public synchronized boolean applyMatchEndResult(String resultJson) {
      return applyMatchEndResult(resultJson,
            this.currentGameMode == null ? null : this.currentGameMode.getModeName());
   }

   public synchronized boolean applyMatchEndResult(String resultJson, String expectedMode) {
      if (!isValidMatchEndResult(resultJson, expectedMode)) return false;
      if ("SURVIVAL".equals(expectedMode)) {
         if (this.authoritativeGameModeResolved) {
            if (this.currentGameMode == null || !"SURVIVAL".equals(this.currentGameMode.getModeName())) return false;
         } else {
            this.currentGameMode = new SurvivalMode();
            this.authoritativeGameModeResolved = true;
         }
      } else if (!applyAuthoritativeGameMode(expectedMode)) return false;
      String normalized = new JsonReader().parse(resultJson).toString();
      if (this.matchResultJson != null) return this.matchResultJson.equals(normalized);
      this.matchResultJson = normalized;
      this.roomStatus = "ENDED";
      this.sessionState = SessionState.ENDED;
      this.notifyRoomLobbyStateChanged();
      return true;
   }

   private static String jsonString(JsonValue value) {
      return value != null && value.isString() ? value.asString() : null;
   }

   private static int jsonNonNegativeInt(JsonValue value) {
      if (value == null || !value.isNumber()) return -1;
      double number = value.asDouble();
      return Double.isFinite(number) && number >= 0d && number <= Integer.MAX_VALUE
            && number == Math.floor(number) ? (int) number : -1;
   }

   void setInternetTransportFactoryForTests(Supplier<InternetTransport> factory) {
      this.internetTransportFactory = factory != null ? factory : InternetTransport::new;
   }

   private synchronized void cancelSessionHandshakeTimeout() {
      ScheduledFuture<?> pending = sessionHandshakeTimeoutTask;
      sessionHandshakeTimeoutTask = null;
      if (pending != null) pending.cancel(false);
   }

   private synchronized void cancelReconnectRetry() {
      ScheduledFuture<?> pending = reconnectRetryTask;
      reconnectRetryTask = null;
      if (pending != null) pending.cancel(false);
   }

   private void cancelRoomOperationTimeout(String requestId) {
      if (requestId == null) return;
      ScheduledFuture<?> pending = pendingRoomOperationTimeouts.remove(requestId);
      if (pending != null) pending.cancel(false);
   }

   private synchronized void clearPendingLocalLanNativeMove() {
      PendingLocalLanNativeMove pending = pendingLocalLanNativeMove;
      pendingLocalLanNativeMove = null;
      completedLocalLanNativeMoveGeneration = -1L;
      completedLocalLanNativeMoveDestination = -1;
      completedLocalLanNativeMoveAction = null;
      cancelLocalLanNativeHostMoveTimeout(pendingLocalLanHostNativeMove);
      pendingLocalLanHostNativeMove = null;
      completedLocalLanHostNativeMoveGeneration = -1L;
      completedLocalLanHostNativeMoveDestination = -1;
      completedLocalLanHostNativeMoveAction = null;
      if (pending != null && pending.timeoutTask != null) {
         pending.timeoutTask.cancel(false);
         pending.timeoutTask = null;
      }
   }

   private void clearPendingRoomOperations() {
      clearPendingLocalLanNativeMove();
      pendingRoomOperations.clear();
      acknowledgedRoomOperations.clear();
      pendingRoomHeroClassSelections.clear();
      requestedRoomHeroClass = null;
      RoomLobbyState.clear();
      for (ScheduledFuture<?> pending : pendingRoomOperationTimeouts.values()) {
         if (pending != null) pending.cancel(false);
      }
      pendingRoomOperationTimeouts.clear();
   }

   private synchronized void scheduleSessionHandshakeTimeout(long generation, NetworkTransport transport, boolean reconnecting) {
      cancelSessionHandshakeTimeout();
      sessionHandshakeTimeoutTask = SESSION_SCHEDULER.schedule(
              () -> onSessionHandshakeTimeout(generation, transport, reconnecting),
              sessionHandshakeTimeoutMs, TimeUnit.MILLISECONDS);
   }

   private synchronized void onSessionHandshakeTimeout(long generation, NetworkTransport transport, boolean reconnecting) {
      if (generation != sessionGeneration || activeTransport != transport) return;
      sessionHandshakeTimeoutTask = null;
      if (!networkAvailable || !appInForeground) return;
       if (reconnecting) {
         if (!reconnectHandshakePending || sessionToken == null) return;
         reconnectHandshakePending = false;
         scheduleReconnectRetry("RECONNECT_HANDSHAKE_TIMEOUT");
         return;
      }
      if (sessionToken != null || (sessionState != SessionState.CONNECTING
              && sessionState != SessionState.TRANSPORT_CONNECTED)) return;
      failInitialSession("SESSION_HANDSHAKE_TIMEOUT");
   }

   private synchronized void scheduleReconnectRetry(String reason) {
      if (!networkAvailable || !appInForeground) {
         cancelReconnectRetry();
         reconnectHandshakePending = false;
         cancelSessionHandshakeTimeout();
         sessionState = SessionState.RECONNECTING;
         sessionError = networkAvailable ? "APP_BACKGROUND" : "NETWORK_UNAVAILABLE";
        notifyRoomLobbyStateChanged();
         return;
      }
      if (!isMultiplayerActive || sessionToken == null || sessionGeneration <= 0L) return;
      if (reconnectRetryTask != null && !reconnectRetryTask.isDone()) return;
      if (reconnectAttemptCount >= maxReconnectAttempts) {
         cancelSessionHandshakeTimeout();
         reconnectHandshakePending = false;
         clearPendingRoomOperations();
         isMultiplayerActive = false;
         sessionState = SessionState.FAILED;
         sessionError = "RECONNECT_ATTEMPTS_EXHAUSTED";
         notifyRoomLobbyStateChanged();
         NetworkTransport failed = activeTransport;
         activeTransport = null;
         if (failed != null) {
            try { failed.disconnect(); } catch (RuntimeException ignored) {}
         }
         return;
      }
      final long generation = sessionGeneration;
      final int attempt = ++reconnectAttemptCount;
      final long multiplier = 1L << Math.min(attempt - 1, 4);
      final long delay = Math.min(reconnectBaseDelayMs * multiplier, 4000L);
      reconnectHandshakePending = false;
      sessionState = SessionState.RECONNECTING;
       notifyRoomLobbyStateChanged();
      reconnectRetryTask = SESSION_SCHEDULER.schedule(() -> {
         synchronized (MultiplayerManager.this) {
            if (generation != sessionGeneration || !isMultiplayerActive
                    || sessionState != SessionState.RECONNECTING) return;
            reconnectRetryTask = null;
            if (!reconnectInternetSession()) scheduleReconnectRetry("RECONNECT_START_FAILED");
         }
      }, delay, TimeUnit.MILLISECONDS);
   }

   void setSessionTimingForTests(long handshakeTimeoutMs, long operationTimeoutMs, long reconnectDelayMs, int retries) {
      sessionHandshakeTimeoutMs = Math.max(1L, handshakeTimeoutMs);
      roomOperationTimeoutMs = Math.max(1L, operationTimeoutMs);
      reconnectBaseDelayMs = Math.max(1L, reconnectDelayMs);
      maxReconnectAttempts = Math.max(0, retries);
   }
   void armLocalLanNativeHostMoveResponseTimeout(
           PendingLocalLanHostNativeMove pending, long timeoutMs) {
      if (pending == null || pending.stalled) return;
      cancelLocalLanNativeHostMoveTimeout(pending);
      pending.timeoutTask = SESSION_SCHEDULER.schedule(() -> {
         Runnable timeout = () -> markLocalLanNativeHostMoveStalled(pending);
         if (com.badlogic.gdx.Gdx.app == null || Game.isOnRenderThread()) {
            timeout.run();
         } else {
            Game.runOnRenderThread(new Callback() {
               @Override public void call() { timeout.run(); }
            });
         }
      }, Math.max(1L, timeoutMs), TimeUnit.MILLISECONDS);
   }

   private synchronized void cancelLocalLanNativeHostMoveTimeout(
           PendingLocalLanHostNativeMove pending) {
      if (pending == null) return;
      ScheduledFuture<?> timeout = pending.timeoutTask;
      pending.timeoutTask = null;
      if (timeout != null) timeout.cancel(false);
   }

   private synchronized void markLocalLanNativeHostMoveStalled(
           PendingLocalLanHostNativeMove pending) {
      if (pending == null || pendingLocalLanHostNativeMove != pending
              || pending.sessionGeneration != sessionGeneration) return;
      pending.stalled = true;
      cancelLocalLanNativeHostMoveTimeout(pending);
      completedLocalLanHostNativeMoveGeneration = -1L;
      completedLocalLanHostNativeMoveDestination = -1;
      completedLocalLanHostNativeMoveAction = null;
      roomLifecycleError = "LOCAL_NATIVE_HOST_MOVE_SNAPSHOT_TIMEOUT";
      // A possibly committed movement is never unlocked by timeout or an uncorrelated late reply.
      notifyRoomLobbyStateChanged();
   }
   public long getSessionGeneration() { return sessionGeneration; }
   long getSessionGenerationForTests() { return getSessionGeneration(); }

   private void notifyRoomLobbyStateChanged() {
      final long generation = sessionGeneration;
      if (com.badlogic.gdx.Gdx.app == null) {
         RoomLobbyState.touch();
      } else {
         com.watabou.noosa.Game.runOnRenderThread(() -> com.watabou.noosa.Game.runWithRenderThreadGuard(
                 () -> generation == sessionGeneration, RoomLobbyState::touch));
      }
   }

   public void onNetworkAvailabilityChanged(boolean available) {
      NetworkTransport disconnect = null;
      synchronized (this) {
         if (networkAvailable == available) return;
         networkAvailable = available;
         if (!available) {
            if (activeTransport instanceof InternetTransport && sessionToken != null && isMultiplayerActive) {
               cancelReconnectRetry();
               cancelSessionHandshakeTimeout();
               reconnectHandshakePending = false;
               sessionState = SessionState.RECONNECTING;
               sessionError = "NETWORK_UNAVAILABLE";
               disconnect = activeTransport;
       notifyRoomLobbyStateChanged();
            } else if (activeTransport instanceof InternetTransport && sessionToken == null
                    && (sessionState == SessionState.CONNECTING || sessionState == SessionState.TRANSPORT_CONNECTED)) {
               failInitialSession("NETWORK_UNAVAILABLE");
            }
         } else if (sessionToken != null && isMultiplayerActive && activeTransport instanceof InternetTransport
                 && !activeTransport.isConnected() && appInForeground) {
            reconnectAttemptCount = 0;
            scheduleReconnectRetry("NETWORK_AVAILABLE");
         }
      }
      if (disconnect != null) {
         try { disconnect.disconnect(); } catch (RuntimeException ignored) {}
      }
   }

   public synchronized void onAppBackgrounded() {
      if (!appInForeground) return;
      appInForeground = false;
      cancelReconnectRetry();
      if (reconnectHandshakePending || initialSessionHandshakePending) cancelSessionHandshakeTimeout();
   }

   public void onAppForegrounded() {
      NetworkTransport transport;
      boolean retry;
      boolean resumeHandshake;
      synchronized (this) {
         if (appInForeground) return;
         appInForeground = true;
         if (!networkAvailable || !(activeTransport instanceof InternetTransport)) return;
         transport = activeTransport;
         if (initialSessionHandshakePending && !transport.isConnected()) {
            failInitialSession("NETWORK_UNAVAILABLE");
            return;
         }
         if (sessionToken == null && !initialSessionHandshakePending) return;
         if (!isMultiplayerActive && !initialSessionHandshakePending) return;
         resumeHandshake = (reconnectHandshakePending || initialSessionHandshakePending) && transport.isConnected();
         if (reconnectHandshakePending && !transport.isConnected()) {
            cancelSessionHandshakeTimeout();
            reconnectHandshakePending = false;
         }
         retry = !reconnectHandshakePending && !initialSessionHandshakePending
                 && (!transport.isConnected() || sessionState == SessionState.RECONNECTING);
         if (retry) reconnectAttemptCount = 0;
         if (resumeHandshake) scheduleSessionHandshakeTimeout(sessionGeneration, transport, reconnectHandshakePending);
      }
      if (resumeHandshake) {
         ((InternetTransport) transport).probeNow();
         return;
      }
      if (retry) {
         if (transport.isConnected()) {
            try { transport.disconnect(); } catch (RuntimeException ignored) {}
         }
         synchronized (this) {
            if (activeTransport == transport && sessionToken != null && isMultiplayerActive
                    && networkAvailable && appInForeground && !reconnectHandshakePending) {
               scheduleReconnectRetry("APP_FOREGROUND");
            }
         }
      } else if (transport.isConnected()) {
         ((InternetTransport) transport).probeNow();
      }
   }

   boolean isNetworkAvailableForTests() { return networkAvailable; }
   boolean isAppInForegroundForTests() { return appInForeground; }
   boolean isInitialSessionHandshakePendingForTests() { return initialSessionHandshakePending; }
   int getReconnectAttemptCountForTests() { return reconnectAttemptCount; }
   synchronized boolean isSessionGenerationCurrent(long generation) {
      return isMultiplayerActive && activeTransport != null && sessionGeneration == generation;
   }

   boolean isReconnectHandshakePendingForTests() { return reconnectHandshakePending; }
   boolean isCurrentTransportForTests(NetworkTransport transport) { return activeTransport == transport; }
   boolean isRejectedCredentialForTests(Throwable error) { return isRejectedSessionCredential(error); }

   private void dispatchTransportMessage(final NetworkTransport transport, final long generation,
                                         final NetworkMessage message) {
      synchronized (this) {
         if (activeTransport != transport || sessionGeneration != generation) return;
      }
      Runnable applyMessage = () -> {
         synchronized (MultiplayerManager.this) {
            if (activeTransport != transport || sessionGeneration != generation) return;
            if (!(transport instanceof InternetTransport) || transport.isConnected()) {
               MultiplayerManager.this.onMessageReceived(message);
            }
         }
      };
      if (com.badlogic.gdx.Gdx.app == null) {
         // Pure JVM lifecycle tests have no LibGDX application; production always dispatches.
         applyMessage.run();
      } else {
         com.watabou.noosa.Game.runOnRenderThread(applyMessage::run);
      }
   }

   private void dispatchTransportStateCallback(final NetworkTransport transport, final long generation,
                                               final Runnable action) {
      synchronized (this) {
         if (activeTransport != transport || sessionGeneration != generation) return;
      }
      Runnable applyCallback = () -> {
         synchronized (MultiplayerManager.this) {
            if (activeTransport != transport || sessionGeneration != generation) return;
            action.run();
         }
      };
      if (com.badlogic.gdx.Gdx.app == null) {
         // Pure JVM lifecycle tests have no LibGDX application; production always dispatches.
         applyCallback.run();
      } else {
         com.watabou.noosa.Game.runOnRenderThread(applyCallback::run);
      }
   }

   private void dispatchTransportCallback(NetworkTransport transport, long generation, Runnable action) {
      synchronized (this) {
         if (activeTransport != transport || sessionGeneration != generation) return;
         action.run();
      }
   }
   private TransportCallback callbackFor(final NetworkTransport transport, final long generation) {
      return new TransportCallback() {
         public void onConnected() {
            dispatchTransportCallback(transport, generation, () -> {
               if (!(transport instanceof InternetTransport) || transport.isConnected()) MultiplayerManager.this.onConnected();
            });
         }

         public void onDisconnected(String reason) {
            dispatchTransportStateCallback(transport, generation, () -> MultiplayerManager.this.onDisconnected(reason));
         }

         public void onMessageReceived(NetworkMessage message) {
            dispatchTransportMessage(transport, generation, message);
         }

         public void onError(Throwable error) {
            dispatchTransportStateCallback(transport, generation, () -> MultiplayerManager.this.onError(error));
         }
      };
   }
   public void startSession(String roomCode, String initialPlayerId, NetworkTransport transport) {
      this.startSession(roomCode, initialPlayerId, transport, true);
   }

   /**
    * Supplies the one-use invitation ticket for the next LAN guest connection. Call before
    * startSession(); the manager transfers it into LocalRoomPeerClientSession on first challenge.
    */
   /** Configures an explicit lobby-only reconnect using the last authority-issued member token. */
   public synchronized void configureLocalLanGuestResumeCredential(String playerId, String credential) {
      if (sessionState != SessionState.DISCONNECTED && sessionState != SessionState.FAILED) {
         throw new IllegalStateException("SESSION_ALREADY_ACTIVE");
      }
      if (playerId == null || !playerId.matches("[A-Za-z0-9._~-]{1,128}")
              || credential == null || !credential.matches("[A-Za-z0-9_-]{43}")) {
         throw new IllegalArgumentException("ROOM_RESUME_CREDENTIAL_INVALID");
      }
      prepareLocalLanCoopMode();
      localLanGuestInvitationTicket = null;
      localLanGuestResumePlayerId = playerId;
      localLanGuestResumeCredential = credential;
   }

   public synchronized String getLocalLanGuestResumePlayerId() {
      return localLanGuestResumePlayerId;
   }

   public synchronized String getLocalLanGuestResumeCredential() {
      return localLanGuestResumeCredential;
   }

   private synchronized void clearLocalLanGuestResumeCredential() {
      localLanGuestResumeCredential = null;
      localLanGuestResumePlayerId = null;
      localLanClearResumeAfterLeave = false;
   }

   /** The current LAN authority adapter implements Co-op only; never inherit a previous Internet mode. */
   private void prepareLocalLanCoopMode() {
      currentGameMode = new CoopMode();
      authoritativeGameModeResolved = false;
   }
   public synchronized void configureLocalLanGuestInvitationTicket(String invitationTicket) {
      if (sessionState != SessionState.DISCONNECTED && sessionState != SessionState.FAILED) {
         throw new IllegalStateException("SESSION_ALREADY_ACTIVE");
      }
      if (invitationTicket == null || !invitationTicket.matches("[A-Za-z0-9_-]{40,128}")) {
         throw new IllegalArgumentException("ROOM_INVITATION_TICKET_INVALID");
      }
      prepareLocalLanCoopMode();
      clearLocalLanGuestResumeCredential();
      localLanGuestInvitationTicket = invitationTicket;
   }

   /**
    * Prepares the host authority and installs its socket listener before LANTransport.startServer().
    * The native seed and CREATE_ROOM are deliberately deferred until the local LAN_HOST transport
    * callback has moved this Manager into TRANSPORT_CONNECTED.
    */
   public synchronized void configureLocalLanHost(LANTransport transport, String hostPlayerId) {
      if (transport == null) throw new IllegalArgumentException("LAN_TRANSPORT_REQUIRED");
      if (hostPlayerId == null || !hostPlayerId.matches("[A-Za-z0-9._~-]{1,80}")) {
         throw new IllegalArgumentException("LOCAL_ROOM_HOST_ID_INVALID");
      }
      if (sessionState != SessionState.DISCONNECTED && sessionState != SessionState.FAILED) {
         throw new IllegalStateException("SESSION_ALREADY_ACTIVE");
      }
      if (localLanHostTransport != null) {
         throw new IllegalStateException("LOCAL_ROOM_HOST_ALREADY_PREPARED");
      }

      prepareLocalLanCoopMode();

      SPDNativeRoomAuthorityPort nativePort = new SPDNativeRoomAuthorityPort();
      String hostConnectionId = "local-host-" + UUID.randomUUID().toString();
      LocalRoomAuthority authority = new LocalRoomAuthority(hostPlayerId, hostConnectionId, nativePort);
      LANLocalRoomAuthorityPeerListener.EventHandler events =
              new LANLocalRoomAuthorityPeerListener.EventHandler() {
         @Override public void onPeerAuthenticated(String connectionId, String transportPlayerId,
                                                   LocalRoomAuthority.Session session) {
            // The adapter owns the connection -> authenticated Session binding.
         }

         @Override public void onAuthorityResult(String connectionId, String transportPlayerId,
                                                 LocalRoomAuthority.Session session,
                                                 LocalRoomAuthority.Result result) {
            // Recipient-bound deliveries are routed by LANLocalRoomAuthorityPeerListener.
         }

         @Override public void onPeerDisconnected(String connectionId, String transportPlayerId,
                                                  LocalRoomAuthority.Session session,
                                                  LocalRoomAuthority.Result result) {
            // Disconnect deliveries are routed by the adapter before this observer callback.
         }

         @Override public void onPeerRejected(String connectionId, String transportPlayerId, String reason) {
            // An invalid peer is isolated; the host room remains available to other guests.
         }

         @Override public boolean onNativeMoveRequest(
                 String connectionId, String transportPlayerId,
                 LocalRoomAuthority.Session session, NetworkMessage request,
                 LocalRoomAuthority.NativeMoveAdmission admission,
                 LANLocalRoomAuthorityPeerListener.EventHandler.NativeMoveRequestCompletion completion) {
            return MultiplayerManager.this.submitLocalLanNativeMoveRequest(
                    transport, nativePort, authority, connectionId, transportPlayerId,
                    session, request, admission, completion);
         }

         @Override public void onHostAuthorityDelivery(NetworkMessage message) {
            // LocalRoomAuthority already authenticated this exact in-process Host recipient.
            // Scope the trusted-delivery marker so Guest transport messages still require HMAC.
            synchronized (MultiplayerManager.this) {
               if (activeTransport == transport && localLanHostAuthority == authority) {
                  boolean previousVerifiedDelivery = localLanProcessingVerifiedDelivery;
                  localLanProcessingVerifiedDelivery = true;
                  try {
                     MultiplayerManager.this.onMessageReceived(message);
                  } finally {
                     localLanProcessingVerifiedDelivery = previousVerifiedDelivery;
                  }
               }
            }
         }
      };

      LANLocalRoomAuthorityPeerListener listener =
              LANLocalRoomAuthorityPeerListener.install(authority, transport, hostPlayerId, events);
      localLanHostTransport = transport;
      localLanHostNativePort = nativePort;
      localLanHostAuthority = authority;
      localLanHostPeerListener = listener;
   }

   /**
    * Transfers one authenticated LAN MOVE lease into the exact RemoteHero's Actor scheduler turn.
    * All live-world identity checks run on Render; the Actor guard uses only lock-free session/
    * lease tokens and the captured Level identity. Final room commit and result publication happen
    * on the final Render callback while the room-wide lease is still owned by the mailbox.
    */
   private boolean submitLocalLanNativeMoveRequest(
           LANTransport transport,
           SPDNativeRoomAuthorityPort nativePort,
           LocalRoomAuthority authority,
           String connectionId,
           String transportPlayerId,
           LocalRoomAuthority.Session session,
           NetworkMessage wireRequest,
           LocalRoomAuthority.NativeMoveAdmission admission,
           LANLocalRoomAuthorityPeerListener.EventHandler.NativeMoveRequestCompletion completion) {
      if (!Game.isOnRenderThread() || transport == null || nativePort == null || authority == null
              || session == null || wireRequest == null || admission == null
              || completion == null || !admission.isAdmitted()
              || activeTransport != transport || localLanHostTransport != transport
              || localLanHostNativePort != nativePort || localLanHostAuthority != authority
              || !isMultiplayerActive || !transport.isConnected()
              || !authority.isCurrentSession(session)
              || session.getRole() != LocalRoomAuthority.Role.GUEST
              || connectionId == null || !connectionId.equals(session.getConnectionId())
              || transportPlayerId == null || transportPlayerId.trim().isEmpty()
              || wireRequest.messageType != MessageType.NATIVE_MOVE_REQUEST
              || wireRequest.requestId == null || wireRequest.requestId.trim().isEmpty()
              || !session.getPlayerId().equals(wireRequest.senderId)
              || !wireRequest.requestId.equals(admission.getLease().getRequestId())) {
         return false;
      }

      final NativeMoveTransaction.Request request = admission.getRequest();
      final LocalRoomAuthority.NativeMutationLease lease = admission.getLease();
      if (request == null || lease == null || !request.isValid()
              || !request.playerId.equals(session.getPlayerId())
              || !wireRequest.requestId.equals(request.requestId)
              || wireRequest.sequence != request.expectedSequence
              || !NativeMoveStepMailboxTransaction.leaseMatchesRequest(
                      lease, session.getPlayerId(), request)
              || !lease.isCurrentOnGameThread()) {
         return false;
      }

      final RemoteHero actor = lease.resolveRemoteHeroOnGameThread();
      final Level expectedLevel = Dungeon.level;
      final LocalRoomAuthority.WorldState currentWorld = nativePort.currentWorld();
      final Long currentLevelSeed = nativePort.currentLevelSeed();
      if (actor == null || expectedLevel == null || actor.pos != request.fromPosition
              || currentWorld == null || currentLevelSeed == null
              || currentWorld.seed != request.expectedSeed
              || currentWorld.sequence != request.expectedSequence
              || currentWorld.depth != request.expectedDepth
              || currentWorld.branch != request.expectedBranch
              || currentLevelSeed.longValue() != request.expectedLevelSeed
              || !request.expectedPublisherId.equals(currentWorld.publisherPlayerId)
              || request.expectedPublisherTerm != currentWorld.publisherTerm
              || !lease.isBoundToRemoteHeroOnGameThread(actor)) {
         return false;
      }

      final long admittedGeneration = sessionGeneration;
      final AtomicReference<NativeMoveTransaction.Commit> commitRef = new AtomicReference<>();
      return NativeMoveStepMailboxTransaction.submitAuthoritative(
              actor, expectedLevel, request.targetPosition, session.getPlayerId(), request, lease,
              () -> lease.isOpenForActorContinuation()
                      && admittedGeneration == sessionGeneration
                      && activeTransport == transport
                      && localLanHostTransport == transport
                      && localLanHostAuthority == authority
                      && localLanHostNativePort == nativePort
                      && isMultiplayerActive
                      && Dungeon.level == expectedLevel,
              (moveRequest, prepared) -> {
                 if (!Game.isOnRenderThread()
                         || activeTransport != transport
                         || localLanHostAuthority != authority
                         || localLanHostNativePort != nativePort
                         || admittedGeneration != sessionGeneration
                         || !authority.isCurrentSession(session)
                         || !lease.isCurrentOnGameThread()
                         || !lease.isBoundToRemoteHeroOnGameThread(actor)
                         || Dungeon.level != expectedLevel) {
                    return CompletableFuture.completedFuture(
                            NativeMoveStepMailboxTransaction.AuthorityResult.rejected(
                                    "NATIVE_MOVE_AUTHORITY_CONTEXT_STALE"));
                 }
                 try {
                    NativeMoveTransaction.Commit commit = nativePort.commitMove(moveRequest, prepared);
                    if (commit == null || !commit.isValidFor(moveRequest)) {
                       return CompletableFuture.completedFuture(
                               NativeMoveStepMailboxTransaction.AuthorityResult.rejected(
                                       "NATIVE_MOVE_NATIVE_COMMIT_REJECTED"));
                    }
                    commitRef.set(commit);
                    return CompletableFuture.completedFuture(
                            NativeMoveStepMailboxTransaction.AuthorityResult.accepted(commit));
                 } catch (RuntimeException nativeCommitFailure) {
                    return CompletableFuture.completedFuture(
                            NativeMoveStepMailboxTransaction.AuthorityResult.rejected(
                                    "NATIVE_MOVE_NATIVE_COMMIT_FAILED"));
                 }
              },
              (outcome, failure) -> {
                 // Actor-thread completion is intentionally observational; socket/session delivery
                 // is deferred to the final Render callback below.
              },
              (outcome, failure) -> {
                 if (outcome == NativeMoveStepMailboxTransaction.Outcome.COMMITTED) {
                    NativeMoveTransaction.Commit commit = commitRef.get();
                    try {
                       if (commit == null) {
                          throw new IllegalStateException("NATIVE_MOVE_AUTHORITY_COMMIT_MISSING");
                       }
                       LocalRoomAuthority.Result finalized =
                               authority.finalizeNativeMoveCommit(lease, request, wireRequest, commit);
                       if (finalized == null || !finalized.isAccepted()) {
                          completion.onCompleted(authority.rejectNativeMoveRequest(
                                  session, wireRequest, "NATIVE_MOVE_FINALIZATION_REJECTED"));
                          throw new IllegalStateException("NATIVE_MOVE_FINALIZATION_REJECTED");
                       }
                       completion.onCompleted(finalized);
                    } catch (RuntimeException finalizationFailure) {
                       try {
                          completion.onCompleted(authority.rejectNativeMoveRequest(
                                  session, wireRequest, "NATIVE_MOVE_FINALIZATION_FAILED"));
                       } catch (RuntimeException ignored) {
                          // Quarantine still takes precedence over a result-delivery failure.
                       }
                       throw finalizationFailure;
                    }
                    return;
                 }

                 String errorCode = nativeMoveFailureCode(outcome, failure);
                 LocalRoomAuthority.Result rejected =
                         authority.rejectNativeMoveRequest(session, wireRequest, errorCode);
                 completion.onCompleted(rejected);
              });
   }

    /**
     * Queues a Host-originated step from the exact local Hero Actor turn. Trusted admission and
     * lease acquisition happen on Render before Native preparation is allowed to run on Actor.
     */
    boolean submitLocalLanNativeHostMoveStep(Hero hero, HeroAction.Move action) {
       if (hero == null || action == null || !Actor.isCurrentActorTurn(hero)
               || hero instanceof RemoteHero || hero != Dungeon.hero || hero.curAction != action
               || !isLocalLanHost() || !isLocalLanSession() || !isMultiplayerActive
               || !roomMembership || !roomSnapshotReady || roomSequence != lastSequence
               || !"PLAYING".equals(roomStatus) || floorTransitionPending
               || roomLifecycleVersion != 1 || hasPendingResync()
               || localLanHostTransport == null || !localLanHostTransport.isConnected()
               || localLanHostAuthority == null || localLanHostNativePort == null
               || localLanHostPeerListener == null) {
          return false;
       }

       PendingLocalLanHostNativeMove existing = pendingLocalLanHostNativeMove;
       if (existing != null) {
          return existing.sessionGeneration == sessionGeneration
                  && existing.actor == hero && existing.action == action;
       }

       Level level = Dungeon.level;
       if (level == null || action.dst < 0 || action.dst >= level.length()
               || hero.pos < 0 || hero.pos >= level.length() || hero.pos == action.dst) return false;

       int target = LocalLanNativeMoveStep.resolveNextStep(hero, level, action.dst);
       if (target < 0 || target >= level.length() || !level.adjacent(hero.pos, target)) return false;

       final LANTransport transport = localLanHostTransport;
       final SPDNativeRoomAuthorityPort nativePort = localLanHostNativePort;
       final LocalRoomAuthority authority = localLanHostAuthority;
       final LANLocalRoomAuthorityPeerListener listener = localLanHostPeerListener;
       final long admittedGeneration = sessionGeneration;
       final String playerId = localPlayerId;
       if (playerId == null || !playerId.equals(authority.getHostSession().getPlayerId())) return false;

       final String requestId = UUID.randomUUID().toString();
       final int source = hero.pos;
       final int destination = action.dst;
       final PendingLocalLanHostNativeMove pending = new PendingLocalLanHostNativeMove(
               requestId, admittedGeneration, playerId, source, target, destination,
               action, hero, level);
       final AtomicReference<NativeMoveTransaction.Request> requestRef = new AtomicReference<>();
       final AtomicReference<LocalRoomAuthority.NativeMutationLease> leaseRef = new AtomicReference<>();
       final AtomicReference<NativeMoveTransaction.Commit> commitRef = new AtomicReference<>();

       pendingLocalLanHostNativeMove = pending;
       completedLocalLanHostNativeMoveGeneration = -1L;
       completedLocalLanHostNativeMoveDestination = -1;
       completedLocalLanHostNativeMoveAction = null;

       boolean submitted = NativeMoveStepMailboxTransaction.submitAuthoritativeLocal(
               hero, action, level, target, playerId, requestRef, leaseRef,
               () -> {
                  if (!Game.isOnRenderThread()
                          || activeTransport != transport || localLanHostTransport != transport
                          || localLanHostNativePort != nativePort || localLanHostAuthority != authority
                          || localLanHostPeerListener != listener || admittedGeneration != sessionGeneration
                          || pendingLocalLanHostNativeMove != pending || !isLocalLanHost()
                          || !isMultiplayerActive || !transport.isConnected()
                          || !roomMembership || !roomSnapshotReady
                          || !"PLAYING".equals(roomStatus) || floorTransitionPending
                          || hasPendingResync() || Dungeon.hero != hero || hero.curAction != action
                          || Dungeon.level != level || hero.pos != source) {
                     throw new IllegalStateException("LOCAL_NATIVE_HOST_MOVE_ADMISSION_CONTEXT_STALE");
                  }
                  Long floorSeed = nativePort.currentLevelSeed();
                  if (floorSeed == null) {
                     throw new IllegalStateException("LOCAL_NATIVE_HOST_MOVE_LEVEL_SEED_UNAVAILABLE");
                  }
                  LocalRoomAuthority.NativeMoveAdmission admission =
                          authority.admitLocalHostNativeMoveRequest(authority.getHostSession(),
                                  requestId, source, target, floorSeed.longValue());
                  if (!admission.isAdmitted()) {
                     throw new IllegalStateException(admission.getErrorCode() == null
                             ? "LOCAL_NATIVE_HOST_MOVE_ADMISSION_REJECTED" : admission.getErrorCode());
                  }
                  NativeMoveTransaction.Request request = admission.getRequest();
                  LocalRoomAuthority.NativeMutationLease lease = admission.getLease();
                  if (!NativeMoveStepMailboxTransaction.leaseMatchesRequest(lease, playerId, request)
                          || !lease.isCurrentOnGameThread()
                          || !lease.isBoundToLocalHeroOnGameThread(hero)) {
                     if (!lease.release()) {
                        throw new IllegalStateException("LOCAL_NATIVE_HOST_MOVE_ADMISSION_LEASE_RELEASE_FAILED");
                     }
                     throw new IllegalStateException("LOCAL_NATIVE_HOST_MOVE_ADMISSION_BINDING_INVALID");
                  }
                  pending.request = request;
                  requestRef.set(request);
                  leaseRef.set(lease);
                  return CompletableFuture.completedFuture(null);
               },
               () -> {
                  NativeMoveTransaction.Request request = requestRef.get();
                  LocalRoomAuthority.NativeMutationLease lease = leaseRef.get();
                  return request != null && lease != null && lease.isOpenForActorContinuation()
                          && pendingLocalLanHostNativeMove == pending
                          && pending.sessionGeneration == sessionGeneration
                          && pending.actor == hero && pending.action == action
                          && hero == Dungeon.hero && hero.curAction == action;
               },
               (request, prepared) -> {
                  LocalRoomAuthority.NativeMutationLease lease = leaseRef.get();
                  if (!Game.isOnRenderThread() || request == null || lease == null
                          || activeTransport != transport || localLanHostTransport != transport
                          || localLanHostAuthority != authority || localLanHostNativePort != nativePort
                          || localLanHostPeerListener != listener || admittedGeneration != sessionGeneration
                          || pendingLocalLanHostNativeMove != pending || !isLocalLanHost()
                          || !authority.isCurrentSession(authority.getHostSession())
                          || !lease.isCurrentOnGameThread()
                          || !lease.isBoundToLocalHeroOnGameThread(hero)
                          || Dungeon.hero != hero || hero.curAction != action || Dungeon.level != level
                          || hero.pos != request.targetPosition) {
                     return CompletableFuture.completedFuture(
                             NativeMoveStepMailboxTransaction.AuthorityResult.rejected(
                                     "LOCAL_NATIVE_HOST_MOVE_AUTHORITY_CONTEXT_STALE"));
                  }
                  try {
                     NativeMoveTransaction.Commit commit = nativePort.commitMove(request, prepared);
                     if (commit == null || !commit.isValidFor(request)) {
                        return CompletableFuture.completedFuture(
                                NativeMoveStepMailboxTransaction.AuthorityResult.rejected(
                                        "LOCAL_NATIVE_HOST_MOVE_NATIVE_COMMIT_REJECTED"));
                     }
                     commitRef.set(commit);
                     return CompletableFuture.completedFuture(
                             NativeMoveStepMailboxTransaction.AuthorityResult.accepted(commit));
                  } catch (RuntimeException nativeCommitFailure) {
                     return CompletableFuture.completedFuture(
                             NativeMoveStepMailboxTransaction.AuthorityResult.rejected(
                                     "LOCAL_NATIVE_HOST_MOVE_NATIVE_COMMIT_FAILED"));
                  }
               },
               (outcome, failure) -> {
                  if (outcome == NativeMoveStepMailboxTransaction.Outcome.COMMITTED
                          || outcome == NativeMoveStepMailboxTransaction.Outcome.ROLLBACK_FAILED) return;
                  if (hero == Dungeon.hero && hero.curAction == action) {
                     hero.rejectUnsupportedMultiplayerWorldAction();
                  }
               },
               (outcome, failure) -> {
                  LocalRoomAuthority.NativeMutationLease lease = leaseRef.get();
                  NativeMoveTransaction.Request request = requestRef.get();
                  if (outcome == NativeMoveStepMailboxTransaction.Outcome.COMMITTED) {
                     localLanNativeHostMoveFinalizerDiagnostic = "entered-committed";
                     try {
                     NativeMoveTransaction.Commit commit = commitRef.get();
                     if (!Game.isOnRenderThread() || lease == null || request == null || commit == null
                             || pendingLocalLanHostNativeMove != pending
                             || admittedGeneration != sessionGeneration
                             || activeTransport != transport || localLanHostTransport != transport
                             || localLanHostAuthority != authority || localLanHostNativePort != nativePort
                             || localLanHostPeerListener != listener || !isLocalLanHost()
                             || !lease.isCurrentOnGameThread()
                             || !lease.isBoundToLocalHeroOnGameThread(hero)
                             || Dungeon.hero != hero || Dungeon.level != level
                             || hero.curAction != action || hero.pos != target
                             || hero.sprite == null || hero.sprite.isMoving) {
                        throw new IllegalStateException("LOCAL_NATIVE_HOST_MOVE_RENDER_FINALIZER_CONTEXT_INVALID");
                     }
                     localLanNativeHostMoveFinalizerDiagnostic = "context-valid";

                     LocalRoomAuthority.Result finalized =
                             authority.finalizeLocalHostNativeMoveCommit(lease, request, commit);
                     if (finalized == null || !finalized.isAccepted()) {
                        throw new IllegalStateException(finalized == null
                                ? "LOCAL_NATIVE_HOST_MOVE_FINALIZATION_MISSING"
                                : finalized.getErrorCode() == null
                                ? "LOCAL_NATIVE_HOST_MOVE_FINALIZATION_REJECTED" : finalized.getErrorCode());
                     }

                     localLanNativeHostMoveFinalizerDiagnostic =
                             "authority-accepted deliveries=" + finalized.getDeliveries().size();
                     // Start the Host tween only after the complete authority result exists.
                     hero.sprite.move(source, target);
                     localLanNativeHostMoveFinalizerDiagnostic += ";sprite-moving=" + hero.sprite.isMoving;
                     if (!hero.sprite.isMoving) {
                        throw new IllegalStateException("LOCAL_NATIVE_HOST_MOVE_SPRITE_TWEEN_NOT_STARTED");
                     }
                     armLocalLanNativeHostMoveResponseTimeout(pending, LOCAL_LAN_NATIVE_MOVE_RESPONSE_TIMEOUT_MS);
                     localLanNativeHostMoveFinalizerDiagnostic += ";timeout-armed";
                     listener.routeAuthorityResult(finalized);
                     localLanNativeHostMoveFinalizerDiagnostic += ";authority-result-routed";
                     return;
                     } catch (RuntimeException | Error finalizerFailure) {
                        localLanNativeHostMoveFinalizerDiagnostic =
                                "failed:" + finalizerFailure.getClass().getSimpleName()
                                        + ":" + String.valueOf(finalizerFailure.getMessage());
                        throw finalizerFailure;
                     }
                  }

                  if (outcome == NativeMoveStepMailboxTransaction.Outcome.ROLLBACK_FAILED
                          || outcome == NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_AUTHORITY_FAILURE) {
                     roomLifecycleError = "LOCAL_NATIVE_HOST_MOVE_INTEGRITY_HOLD";
                     // Keep the pending marker: no second Host MOVE may race an uncertain world.
                     notifyRoomLobbyStateChanged();
                     return;
                  }

                  if (pendingLocalLanHostNativeMove == pending) {
                     cancelLocalLanNativeHostMoveTimeout(pending);
                     pendingLocalLanHostNativeMove = null;
                  }
                  completedLocalLanHostNativeMoveGeneration = -1L;
                  completedLocalLanHostNativeMoveDestination = -1;
                  completedLocalLanHostNativeMoveAction = null;
                  String failureCode = nativeMoveFailureCode(outcome, failure);
                  roomLifecycleError = "LOCAL_NATIVE_HOST_MOVE_" + failureCode;
                  notifyRoomLobbyStateChanged();
               });

       if (!submitted) {
          if (pendingLocalLanHostNativeMove == pending) {
             cancelLocalLanNativeHostMoveTimeout(pending);
             pendingLocalLanHostNativeMove = null;
          }
          return false;
       }
       return true;
    }

    /** Consumes the one-use permission minted after a complete Host Snapshot has been restored. */
    synchronized boolean consumeLocalLanNativeHostMoveCompletion(Hero hero, HeroAction action) {
       if (completedLocalLanHostNativeMoveGeneration == -1L) return false;
       boolean allowed = hero != null && hero == Dungeon.hero && isLocalLanHost()
               && completedLocalLanHostNativeMoveGeneration == sessionGeneration
               && action instanceof HeroAction.Move && completedLocalLanHostNativeMoveDestination >= 0
               && matchesLocalLanNativeMoveCompletionAction(hero, action,
                       completedLocalLanHostNativeMoveAction, completedLocalLanHostNativeMoveDestination);
       completedLocalLanHostNativeMoveGeneration = -1L;
       completedLocalLanHostNativeMoveDestination = -1;
       completedLocalLanHostNativeMoveAction = null;
       return allowed;
    }
   private static String nativeMoveFailureCode(
           NativeMoveStepMailboxTransaction.Outcome outcome, Throwable failure) {
      String message = failure == null ? null : failure.getMessage();
      if (message != null && message.matches("[A-Z0-9_]{1,96}")) return message;
      if (outcome == NativeMoveStepMailboxTransaction.Outcome.ROLLBACK_FAILED) {
         return "NATIVE_MOVE_ROLLBACK_FAILED";
      }
      if (outcome == NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_AUTHORITY_FAILURE) {
         return "NATIVE_MOVE_AUTHORITY_FAILED";
      }
      if (outcome == NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_INVALID_AUTHORITY_COMMIT) {
         return "NATIVE_MOVE_AUTHORITY_COMMIT_INVALID";
      }
      if (outcome == NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_AUTHORITY_REJECTION) {
         return "NATIVE_MOVE_AUTHORITY_REJECTED";
      }
      return "NATIVE_MOVE_STEP_REJECTED";
   }

   /**
    * Activates the prepared host once LAN_HOST has connected locally. Seed pinning, local command
    * bridge installation and CREATE_ROOM are performed on the caller's game/render thread.
    */
   public synchronized boolean activateLocalLanHost() {
      LANTransport transport = localLanHostTransport;
      SPDNativeRoomAuthorityPort nativePort = localLanHostNativePort;
      LocalRoomAuthority authority = localLanHostAuthority;
      LANLocalRoomAuthorityPeerListener listener = localLanHostPeerListener;
      if (transport == null || nativePort == null || authority == null || listener == null
              || activeTransport != transport || !isMultiplayerActive || !transport.isConnected()
              || sessionState != SessionState.TRANSPORT_CONNECTED || !createRoomOnConnect
              || localPlayerId == null
              || !localPlayerId.equals(authority.getHostSession().getPlayerId())) return false;

      if (!nativePort.prepareHostSeed()) return false;
      LocalRoomAuthorityCommandPort commandPort = new LocalRoomAuthorityCommandPort(
              authority, authority.getHostSession(), listener::routeAuthorityDelivery);
      if (!installLocalRoomAuthorityCommandPort(commandPort)) return false;
      localLanHostCommandPort = commandPort;
      if (!createRoom()) {
         localLanHostCommandPort = null;
         roomLifecycleError = "LOCAL_ROOM_HOST_CREATE_FAILED";
         notifyRoomLobbyStateChanged();
         return false;
      }
      markCurrentLocalLanHostWorldSynchronized();
      return true;
   }

   /**
    * The Host already owns the local Native world; CREATE_ROOM deliberately sends ROOM_STATE
    * without echoing a redundant Snapshot back to that same process. Only adopt the local world
    * as synchronized when the exact Host room projection, pinned run identity, complete Native
    * world, current publisher and buildable full Snapshot all agree.
    */
   private synchronized void markCurrentLocalLanHostWorldSynchronized() {
      LANTransport transport = localLanHostTransport;
      SPDNativeRoomAuthorityPort nativePort = localLanHostNativePort;
      String hostId = localPlayerId;
      Long pinnedSeed = authoritativeSeed;
      if (transport == null || nativePort == null || activeTransport != transport
              || !transport.isConnected() || !isLocalLanHost() || !isLocalLanSession()
              || !roomMembership || roomLifecycleVersion != 1
              || hostId == null || !hostId.equals(roomOwnerId)
              || !"LOBBY".equals(roomStatus)
              || RoomLobbyState.getError() != null || !RoomLobbyState.isSnapshotAvailable()
              || pinnedSeed == null || pinnedSeed.longValue() != Dungeon.seed
              || roomSeed != pinnedSeed.longValue() || roomSequence != lastSequence
              || Dungeon.level == null || Dungeon.hero == null) {
         return;
      }

      LocalRoomAuthority.WorldState world = nativePort.currentWorld();
      if (world == null || !world.completeSnapshot || world.transitionPending
              || world.depth < 1 || world.depth != Dungeon.depth || world.branch != Dungeon.branch
              || world.seed != pinnedSeed.longValue() || world.sequence != lastSequence
              || !hostId.equals(world.publisherPlayerId)
              || world.publisherTerm != levelPublisherTerm || !world.publisherReady) {
         return;
      }

      NetworkMessage localSnapshot = nativePort.buildCurrentSnapshotMessage();
      if (localSnapshot == null || localSnapshot.messageType != MessageType.SNAPSHOT
              || localSnapshot.sequence != lastSequence || localSnapshot.payloadJson == null
              || localSnapshot.payloadJson.trim().isEmpty()) {
         return;
      }

      // No restore is needed: this process is the exact publisher and already owns this world.
      markWorldSynchronized();
   }
   /** Returns true only for the active local authority host, never for an Internet room owner. */
   public synchronized boolean isLocalLanHost() {
      return localLanHostAuthority != null && localLanHostTransport != null
              && activeTransport == localLanHostTransport && isMultiplayerActive
              && localLanHostAuthority.isCurrentSession(localLanHostAuthority.getHostSession())
              && localPlayerId != null
              && localPlayerId.equals(localLanHostAuthority.getHostSession().getPlayerId());
   }

   /** True for an active LAN room after its local host or authenticated guest lifecycle is installed. */
   public synchronized boolean isLocalLanSession() {
      return activeTransport instanceof LANTransport && isMultiplayerActive && roomLifecycleSession;
   }

/**
 * The legacy action/snapshot stream is Internet-only. LAN and Bluetooth must use an authenticated
 * room gameplay bridge before sending Native gameplay frames. Room lifecycle commands keep using
 * RoomAuthorityCommandPort, and the one-time ROOM_AUTH_RESPONSE handshake remains separate.
 */
synchronized boolean canSendLegacyGameplayTransportMessage() {
   return isMultiplayerActive && activeTransport != null
         && activeTransport.supportsLegacyGameplayFrames();
}

   /** Creates a fresh one-use invitation for explicit out-of-band sharing from the room lobby. */
   public synchronized String createLocalLanHostInvitationTicket() {
      if (!isLocalLanHost() || !roomMembership || !localPlayerId.equals(roomOwnerId)) {
         throw new IllegalStateException("ROOM_INVITATION_FORBIDDEN");
      }
      return localLanHostAuthority.createInvitation(localLanHostAuthority.getHostSession());
   }

   /** Cancels only a prepared host that has not become the active Manager transport. */
   public synchronized void abortLocalLanHostSetup(LANTransport transport) {
      if (transport == null || localLanHostTransport != transport || activeTransport == transport) return;
      clearLocalLanHostBootstrap();
   }
   public synchronized void startSession(String roomCode, String initialPlayerId, NetworkTransport transport, boolean createRoom) {
      if (transport == null) throw new IllegalArgumentException("TRANSPORT_REQUIRED");
      if (transport instanceof InternetTransport && !networkAvailable) {
         throw new IllegalStateException("NETWORK_UNAVAILABLE");
      }
      if (roomCode == null || roomCode.trim().isEmpty()) throw new IllegalArgumentException("ROOM_ENDPOINT_REQUIRED");
      if (initialPlayerId == null || initialPlayerId.trim().isEmpty()) throw new IllegalArgumentException("PLAYER_ID_REQUIRED");
      if (sessionState != SessionState.DISCONNECTED && sessionState != SessionState.FAILED) {
         throw new IllegalStateException("SESSION_ALREADY_ACTIVE");
      }
      if (transport instanceof LANTransport && createRoom && localLanHostTransport != transport) {
         throw new IllegalStateException("LOCAL_ROOM_HOST_ADAPTER_REQUIRED");
      }
      if ("BLUETOOTH".equalsIgnoreCase(transport.getTransportType())
              && remotePlayers.size() >= BluetoothTransport.MAX_BLUETOOTH_PLAYERS) {
         throw new IllegalArgumentException("Bluetooth supports a maximum of 2 players.");
      }

      sessionGeneration++;
      cancelSessionHandshakeTimeout();
      cancelReconnectRetry();
      clearPendingRoomOperations();
      reconnectAttemptCount = 0;

      boolean internet = "INTERNET".equalsIgnoreCase(transport.getTransportType());
      this.roomLifecycleSession = internet;
      this.roomCode = internet ? buildRoomLifecycleEndpoint(roomCode.trim()) : roomCode.trim();
      this.localPlayerId = initialPlayerId.trim();
      if (this.localLanPeerSession != null) this.localLanPeerSession.close();
      this.localLanPeerSession = null;
      boolean localLanGuest = transport instanceof LANTransport && !createRoom;
      this.localLanTransportPlayerId = localLanGuest ? this.localPlayerId : null;
      if (!localLanGuest) {
         this.localLanGuestInvitationTicket = null;
         clearLocalLanGuestResumeCredential();
      }
      this.sessionToken = null;
      this.initialSessionHandshakePending = false;
      this.reconnectHandshakePending = false;
      this.levelPublisher = false;
      this.levelPublisherId = null;
      this.levelPublisherTerm = -1L;
      this.publisherRebaseSentTerm = -1L;
      this.publisherRebaseRequests.clear();
      this.floorTransitionPending = false;
      this.endAuthorityCombat();
      this.lastSequence = 0L;
      this.lastResyncRequestedSequence = -1L;
      this.lastPublishedLevelKey = null;
      this.nativeWorldTurnCounter = 0L;
      this.authoritativeSeed = null;
      this.matchResultJson = null;
      this.matchResultPresented = false;
      this.authoritativeGameModeResolved = false;
      this.clearPendingUnblessedAnkhRevival();
      WorldSnapshot.clearAppliedSnapshot();
      this.activeTransport = transport;
      this.roomAuthorityCommandPort = new TransportRoomAuthorityCommandPort(transport);
      if (transport instanceof LANTransport) ((LANTransport) transport).setLocalPlayerId(this.localPlayerId);
      this.createRoomOnConnect = createRoom;
      this.sessionError = null;
      this.roomLifecycleError = null;
      this.roomLifecycleVersion = 0;
      this.roomMembership = false;
      this.roomOwnerId = null;
      this.roomStatus = "LOBBY";
      this.roomMemberCount = 0;
      this.roomMaxPlayers = 0;
      this.roomAllReady = false;
      this.roomSnapshotReady = false;
      this.localRoomReady = false;
      this.roomSequence = 0L;
      this.roomSeed = 0L;
      this.isMultiplayerActive = !internet;
      this.sessionState = SessionState.CONNECTING;
      this.initialSessionHandshakePending = internet;
      if (internet) scheduleSessionHandshakeTimeout(sessionGeneration, transport, false);

      try {
         transport.connect(this.roomCode, callbackFor(transport, sessionGeneration));
      } catch (Exception failure) {
         failInitialSession(failure.getMessage() == null ? "CONNECTION_START_FAILED" : failure.getMessage());
      }
   }
   public synchronized boolean reconnectInternetSession() {
      if (!networkAvailable || !appInForeground || !isMultiplayerActive || reconnectHandshakePending || localPlayerId == null || localPlayerId.isEmpty()
              || sessionToken == null || sessionToken.isEmpty() || roomCode == null
              || !(activeTransport instanceof InternetTransport)) return false;
      String endpoint = buildReconnectEndpoint(roomCode, localPlayerId);
      if (endpoint == null) return false;

      NetworkTransport previous = activeTransport;
      RoomAuthorityCommandPort previousCommandPort = roomAuthorityCommandPort;
      InternetTransport replacement = internetTransportFactory.get();
      if (replacement == null) return false;
      activeTransport = replacement;
      roomAuthorityCommandPort = new TransportRoomAuthorityCommandPort(replacement);
      reconnectHandshakePending = true;
      sessionState = SessionState.RECONNECTING;
      try {
         if (previous != null) previous.disconnect();
         replacement.connect(endpoint, callbackFor(replacement, sessionGeneration), sessionToken);
         if (reconnectHandshakePending) {
            scheduleSessionHandshakeTimeout(sessionGeneration, replacement, true);
         }
         return true;
      } catch (Exception failure) {
         cancelSessionHandshakeTimeout();
         reconnectHandshakePending = false;
         if (activeTransport == replacement) {
            activeTransport = previous;
            roomAuthorityCommandPort = previousCommandPort;
         }
         return false;
      }
   }
   static String buildRoomLifecycleEndpoint(String endpoint) {
      if (endpoint != null && !endpoint.trim().isEmpty()) {
         String value = endpoint.trim();
         return !value.contains("?lifecycle=") && !value.contains("&lifecycle=") ? value + (value.contains("?") ? "&" : "?") + "lifecycle=1" : value;
      } else {
         return null;
      }
   }

   static String buildReconnectEndpoint(String endpoint, String playerId) {
      if (endpoint != null && !endpoint.isEmpty() && playerId != null && !playerId.isEmpty()) {
         try {
            String encodedPlayer = URLEncoder.encode(playerId, "UTF-8");
            int fragmentAt = endpoint.indexOf(35);
            String base = fragmentAt >= 0 ? endpoint.substring(0, fragmentAt) : endpoint;
            String fragment = fragmentAt >= 0 ? endpoint.substring(fragmentAt) : "";
            String separator = base.contains("?") ? "&" : "?";
            return base + separator + "playerId=" + encodedPlayer + fragment;
         } catch (Exception var7) {
            return null;
         }
      } else {
         return null;
      }
   }

   public synchronized void endSession() {
      // A user-initiated session teardown is a voluntary room departure, not a recoverable disconnect.
      // Preserve protocol ordering by sending LEAVE before clearing pending CREATE/JOIN state or closing transport.
      leaveRoom();
      clearLocalLanGuestResumeCredential();
      sessionGeneration++;
      cancelSessionHandshakeTimeout();
      cancelReconnectRetry();
      clearPendingRoomOperations();
      isMultiplayerActive = false;
      sessionState = SessionState.DISCONNECTED;
      sessionError = null;
      roomMembership = false;
      roomLifecycleVersion = 0;
      roomLifecycleSession = false;
      roomOwnerId = null;
      roomStatus = "LOBBY";
      roomLifecycleError = null;
      roomMemberCount = 0;
      roomMaxPlayers = 0;
      roomAllReady = false;
      roomSnapshotReady = false;
      localRoomReady = false;
      roomSequence = 0L;
      roomSeed = 0L;

      NetworkTransport previous = activeTransport;
      activeTransport = null;
      roomAuthorityCommandPort = null;
      clearLocalLanGuestAuthentication();
      clearLocalLanHostBootstrap();
      if (previous != null) {
         try { previous.disconnect(); } catch (RuntimeException ignored) {}
      }
      remotePlayers.clear();
      pendingActions.clear();
      pendingDeathmatchRespawnTicket = null;
      pendingDeathmatchRespawnRequestId = null;
      pendingDeathmatchRespawnBeforeHeroStateJson = null;
      pendingDeathmatchRespawnBeforePos = -1;
      actorToServerEntityId.clear();
      serverEntityIdToActor.clear();
      sessionToken = null;
      initialSessionHandshakePending = false;
      reconnectHandshakePending = false;
      reconnectAttemptCount = 0;
      levelPublisher = false;
      levelPublisherId = null;
      levelPublisherTerm = -1L;
      publisherRebaseSentTerm = -1L;
      publisherRebaseRequests.clear();
      floorTransitionPending = false;
      endAuthorityCombat();
      localPlayerId = null;
      roomCode = null;
      lastSequence = 0L;
      lastResyncRequestedSequence = -1L;
      lastPublishedLevelKey = null;
      nativeWorldTurnCounter = 0L;
      authoritativeSeed = null;
      matchResultJson = null;
      matchResultPresented = false;
      authoritativeGameModeResolved = false;
      clearPendingUnblessedAnkhRevival();
      WorldSnapshot.clearAppliedSnapshot();
   }
   public boolean isLevelPublisher() {
      return this.levelPublisher;
   }

   public String getLevelPublisherId() {
      return this.levelPublisherId;
   }

   public long getLevelPublisherTerm() {
      return this.levelPublisherTerm;
   }

   public synchronized void applyLevelPublisherChange(String publisherId, long term) {
      if (term >= 0L && term >= this.levelPublisherTerm) {
         if (term != this.levelPublisherTerm || this.levelPublisherTerm < 0L || Objects.equals(this.levelPublisherId, publisherId)) {
            boolean changed = term > this.levelPublisherTerm || !Objects.equals(this.levelPublisherId, publisherId);
            this.levelPublisherTerm = term;
            this.levelPublisherId = publisherId;
            this.levelPublisher = publisherId != null && publisherId.equals(this.localPlayerId);
            if (changed && this.levelPublisher) {
               this.publisherRebaseSentTerm = -1L;
            }

         }
      }
   }

   public boolean isFloorTransitionPending() {
      return this.floorTransitionPending;
   }

   public void markFloorTransitionPending() {
      this.floorTransitionPending = true;
   }

   public void markFloorTransitionComplete() {
      this.floorTransitionPending = false;
   }

   public void invalidateCurrentLevelPublication() {
      this.lastPublishedLevelKey = null;
   }

   public synchronized void synchronizeNativeWorldTurnCounter(long acceptedTurn) {
      if (acceptedTurn >= 0L) {
         this.nativeWorldTurnCounter = acceptedTurn;
      }

   }

   public synchronized long getNativeWorldTurnCounter() {
      return this.nativeWorldTurnCounter;
   }

   public synchronized void publishPublisherRebase(boolean force) {
      if (this.canSendLegacyGameplayTransportMessage() && this.levelPublisher && Dungeon.level != null && Dungeon.branch == 0 && !this.floorTransitionPending && !this.resolvingAuthorityCombat && this.levelPublisherTerm >= 0L) {
         if (force || this.publisherRebaseSentTerm != this.levelPublisherTerm) {
            String snapshot = SPDLevelSnapshot.currentLevelJson();
            if (snapshot != null && snapshot.length() >= 2 && snapshot.charAt(snapshot.length() - 1) == '}') {
               String var10000 = snapshot.substring(0, snapshot.length() - 1);
               String payload = var10000 + ",\"publisherRebase\":true,\"publisherRebaseTerm\":" + this.levelPublisherTerm + "}";
               NetworkMessage message = new NetworkMessage();
               message.messageType = MessageType.LEVEL_DATA;
               message.senderId = this.localPlayerId;
               message.requestId = UUID.randomUUID().toString();
               message.payloadJson = payload;
               this.publisherRebaseRequests.put(message.requestId, this.levelPublisherTerm);
               this.pendingActions.put(message.requestId, message);
               this.publisherRebaseSentTerm = this.levelPublisherTerm;
               this.activeTransport.send(message);
            } else {
               this.requestResync(this.lastSequence);
            }
         }
      }
   }

   public boolean isResolvingAuthorityCombat() {
      return this.resolvingAuthorityCombat;
   }

   public String getAuthorityCombatRequestId() {
      return this.authorityCombatRequestId;
   }

   public void beginAuthorityCombat(String requestId) {
      this.authorityCombatRequestId = requestId;
      this.resolvingAuthorityCombat = requestId != null && !requestId.isEmpty();
   }

   public void endAuthorityCombat() {
      this.resolvingAuthorityCombat = false;
      this.authorityCombatRequestId = null;
   }

   public boolean isMultiplayerActive() {
      return this.isMultiplayerActive;
   }

   public SessionState getSessionState() {
      return this.sessionState;
   }

   public String getSessionError() {
      return this.sessionError;
   }

   public int getRoomLifecycleVersion() {
      return this.roomLifecycleVersion;
   }

   public boolean isRoomMember() {
      return this.roomMembership;
   }

   public synchronized boolean isActiveTransportConnected() {
      return this.activeTransport != null && this.activeTransport.isConnected();
   }

   public boolean isRoomLifecycleRequired() {
      return this.roomLifecycleSession || this.roomLifecycleVersion >= 1
              || (this.activeTransport != null && "INTERNET".equalsIgnoreCase(this.activeTransport.getTransportType()));
   }

   public boolean isRoomGameplayAllowed() {
      return !this.isRoomLifecycleRequired() || this.sessionState == SessionState.PLAYING;
   }

   public RoomMemberInfo[] getRoomMembers() {
      return RoomLobbyState.getMembers();
   }

   public long getRoomStateRevision() {
      return RoomLobbyState.getRevision();
   }

   public boolean isLocalRoomOwner() {
      return this.localPlayerId != null && this.localPlayerId.equals(this.roomOwnerId);
   }
   public boolean hasPendingRoomOperations() {
      return !this.pendingRoomOperations.isEmpty();
   }

   public String getRoomOwnerId() {
      return this.roomOwnerId;
   }

   public String getRoomStatus() {
      return this.roomStatus;
   }

   static String roomOperationErrorCode(String payloadJson, MessageType operation) {
      String fallback = "ROOM_OPERATION_REJECTED:" + (operation == null ? "UNKNOWN" : operation.name());
      if (payloadJson == null || payloadJson.trim().isEmpty()) return fallback;
      try {
         JsonValue payload = (new JsonReader()).parse(payloadJson);
         JsonValue error = payload == null ? null : payload.get("error");
         if (error != null && error.isString()) {
            String code = error.asString().trim();
            if (code.matches("[A-Za-z0-9_]{3,64}")) return code;
         }
      } catch (RuntimeException malformedPayload) {
      }
      return fallback;
   }

   static String roomOperationAckErrorCode(String payloadJson, MessageType operation) {
      String fallback = "INVALID_ROOM_OPERATION_ACK";
      if (payloadJson == null || payloadJson.trim().isEmpty()) return fallback;
      try {
         JsonValue payload = (new JsonReader()).parse(payloadJson);
         JsonValue accepted = payload == null ? null : payload.get("accepted");
         JsonValue acknowledgedOperation = payload == null ? null : payload.get("operation");
         if (payload == null || !payload.isObject() || accepted == null || !accepted.isBoolean()
                 || !accepted.asBoolean() || acknowledgedOperation == null || !acknowledgedOperation.isString()) {
            return fallback;
         }
         if (operation == null || !operation.name().equals(acknowledgedOperation.asString())) {
            return "ROOM_OPERATION_ACK_MISMATCH";
         }
         return null;
      } catch (RuntimeException malformedPayload) {
         return fallback;
      }
   }
   public synchronized String getRoomLifecycleError() {
      PendingLocalLanHostNativeMove hostPending = pendingLocalLanHostNativeMove;
      if (hostPending != null && hostPending.stalled) {
         return "LOCAL_NATIVE_HOST_MOVE_SNAPSHOT_TIMEOUT";
      }
      return this.roomLifecycleError;
   }

   public int getRoomMemberCount() {
      return this.roomMemberCount;
   }

   public int getRoomMaxPlayers() {
      return this.roomMaxPlayers;
   }

   public boolean areAllRoomMembersReady() {
      return this.roomAllReady;
   }

   public boolean isRoomSnapshotReady() {
      return this.roomSnapshotReady;
   }

   public boolean isLocalRoomReady() {
      return this.localRoomReady;
   }

   private void scheduleRoomOperationTimeout(final String requestId, final long generation) {
      ScheduledFuture<?> timeout = SESSION_SCHEDULER.schedule(() -> {
         if (generation != sessionGeneration) return;
         MessageType expired = pendingRoomOperations.remove(requestId);
         pendingRoomOperationTimeouts.remove(requestId);
         String expiredHeroClass = pendingRoomHeroClassSelections.remove(requestId);
         if (expiredHeroClass != null && expiredHeroClass.equals(requestedRoomHeroClass)) {
            requestedRoomHeroClass = null;
         }
         boolean acknowledged = Boolean.TRUE.equals(acknowledgedRoomOperations.remove(requestId));
         if (expired != null) {
            roomLifecycleError = (acknowledged ? "ROOM_STATE_TIMEOUT:" : "ROOM_OPERATION_TIMEOUT:") + expired.name();
         notifyRoomLobbyStateChanged();
         }
      }, roomOperationTimeoutMs, TimeUnit.MILLISECONDS);
      ScheduledFuture<?> previous = pendingRoomOperationTimeouts.put(requestId, timeout);
      if (previous != null) previous.cancel(false);
      if (timeout.isDone()) pendingRoomOperationTimeouts.remove(requestId, timeout);
   }
   private boolean sendRoomLifecycleOperation(MessageType type, String payload) {
      RoomAuthorityCommandPort commandPort = this.roomAuthorityCommandPort;
      if (!this.isMultiplayerActive || commandPort == null || !commandPort.isAvailable()
              || this.roomLifecycleVersion < 1
              || (commandPort.requiresSessionCredential() && this.sessionToken == null)
              || !RoomAuthorityProtocol.isClientCommand(type) || payload == null) return false;
      NetworkMessage message = new NetworkMessage();
      message.messageType = type;
      message.senderId = this.localPlayerId;
      message.requestId = UUID.randomUUID().toString();
      message.payloadJson = payload;
      if (type == MessageType.HERO_SELECT) {
         try {
            JsonValue selection = new JsonReader().parse(payload);
            JsonValue classValue = selection == null ? null : selection.get("className");
            if (classValue == null || !classValue.isString()
                    || !RoomAuthorityProtocol.isSupportedHeroClassName(classValue.asString())) return false;
            pendingRoomHeroClassSelections.put(message.requestId, classValue.asString());
            requestedRoomHeroClass = classValue.asString();
         } catch (RuntimeException malformedSelection) {
            return false;
         }
      }
      this.pendingRoomOperations.put(message.requestId, type);
      this.acknowledgedRoomOperations.remove(message.requestId);
      notifyRoomLobbyStateChanged();
      this.scheduleRoomOperationTimeout(message.requestId, this.sessionGeneration);
      try {
         commandPort.send(message);
         return true;
      } catch (RuntimeException failure) {
         String failedHeroClass = pendingRoomHeroClassSelections.remove(message.requestId);
         if (failedHeroClass != null && failedHeroClass.equals(requestedRoomHeroClass)) {
            requestedRoomHeroClass = null;
         }
         this.pendingRoomOperations.remove(message.requestId);
         this.acknowledgedRoomOperations.remove(message.requestId);
         this.cancelRoomOperationTimeout(message.requestId);
         this.roomLifecycleError = failure.getMessage() == null ? "ROOM_OPERATION_SEND_FAILED" : failure.getMessage();
         notifyRoomLobbyStateChanged();
         return false;
      }
   }
   private synchronized boolean requirePlayableRoomMode() {
      if (this.currentGameMode == null || !isSupportedAuthoritativeGameMode(this.currentGameMode.getModeName())) {
         this.roomLifecycleError = "UNSUPPORTED_GAME_MODE";
         notifyRoomLobbyStateChanged();
         return false;
      }
      return true;
   }

   public synchronized boolean createRoom() {
      if (!requirePlayableRoomMode()) return false;
      return this.roomLifecycleVersion >= 1 && !this.roomMembership && !hasPendingRoomEntryOperation()
            ? this.sendRoomLifecycleOperation(MessageType.CREATE_ROOM,
                  "{\"gameMode\":\"" + this.currentGameMode.getModeName() + "\"}") : false;
   }

   public synchronized boolean joinRoom() {
      return this.roomLifecycleVersion >= 1 && !this.roomMembership && !hasPendingRoomEntryOperation() ? this.sendRoomLifecycleOperation(MessageType.JOIN_ROOM, "{}") : false;
   }

   /** Declares a member's HeroClass before world creation; Native Hero proof is still required by READY. */
   public synchronized boolean selectRoomHeroClass(String className) {
      if (!isLocalLanSession() || !roomMembership
              || !("LOBBY".equals(roomStatus) || "READY".equals(roomStatus))
              || !RoomAuthorityProtocol.isSupportedHeroClassName(className)) return false;
      if (isRoomHeroClassSelectionConfirmed(className)) return true;
      if (hasPendingRoomHeroClassSelection()) return className.equals(requestedRoomHeroClass);
      Json json = new Json();
      return sendRoomLifecycleOperation(MessageType.HERO_SELECT,
              "{\"className\":" + json.toJson(className) + "}");
   }

   /** True only after the authoritative roster confirms the local member's requested class. */
   public synchronized boolean isRoomHeroClassSelectionConfirmed(String className) {
      if (!isLocalLanSession()) return true;
      if (!roomMembership || !("LOBBY".equals(roomStatus) || "READY".equals(roomStatus))
              || !RoomAuthorityProtocol.isSupportedHeroClassName(className)
              || requestedRoomHeroClass != null || !pendingRoomHeroClassSelections.isEmpty()) return false;
      String playerId = localPlayerId;
      if (playerId == null) return false;
      for (RoomMemberInfo member : RoomLobbyState.getMembers()) {
         if (playerId.equals(member.getPlayerId())) return className.equals(member.getClassName());
      }
      return false;
   }

   public synchronized boolean hasPendingRoomHeroClassSelection() {
      return requestedRoomHeroClass != null || !pendingRoomHeroClassSelections.isEmpty();
   }

   public static String buildRoomReadyPayload(boolean ready, long seed, long sequence, String className, String heroStateJson) {
      StringBuilder payload = new StringBuilder(ready ? 192 : 64);
      payload.append("{\"ready\":").append(ready)
              .append(",\"seed\":").append(seed)
              .append(",\"sequence\":").append(sequence);
      if (ready) {
         if (className == null || className.isEmpty() || heroStateJson == null || heroStateJson.isEmpty()) return null;
         Json json = new Json();
         payload.append(",\"className\":").append(json.toJson(className))
                 .append(",\"heroStateJson\":").append(json.toJson(heroStateJson));
      }
      return payload.append('}').toString();
   }

   public boolean setRoomReady(boolean ready) {
      if (!this.roomMembership || !this.roomSnapshotReady || this.roomSequence != this.lastSequence
              || (this.sessionState != MultiplayerManager.SessionState.WORLD_SYNCED
                  && this.sessionState != MultiplayerManager.SessionState.READY)) return false;
      String className = null;
      String heroStateJson = null;
      if (ready) {
         if (Dungeon.hero == null || Dungeon.level == null || Dungeon.hero.heroClass == null) return false;
         className = Dungeon.hero.heroClass.name();
         heroStateJson = SPDLevelSnapshot.currentHeroStateJson();
      }
      String payload = buildRoomReadyPayload(ready, this.roomSeed, this.roomSequence, className, heroStateJson);
      return payload != null && this.sendRoomLifecycleOperation(MessageType.READY, payload);
   }
   public synchronized boolean requestRoomMatchStart() {
      // LAN rooms are lobby/invitation-only until the authenticated gameplay frame bridge is complete.
      if (isLocalLanSession()) return false;
      if (!requirePlayableRoomMode()) return false;
      return this.roomMembership && this.localPlayerId != null && this.localPlayerId.equals(this.roomOwnerId)
            && this.localRoomReady && this.roomAllReady && this.roomSnapshotReady
            && this.sessionState == MultiplayerManager.SessionState.READY
            ? this.sendRoomLifecycleOperation(MessageType.MATCH_START,
                  "{\"operation\":\"START\",\"seed\":" + this.roomSeed
                        + ",\"sequence\":" + this.roomSequence + "}") : false;
   }

   public boolean cancelRoomMatchStart() {
      return this.roomMembership && this.localPlayerId.equals(this.roomOwnerId)
              && ("LOBBY".equals(this.roomStatus) || "READY".equals(this.roomStatus))
              ? this.sendRoomLifecycleOperation(MessageType.MATCH_START, "{\"operation\":\"CANCEL\"}") : false;
   }

   private boolean hasPendingRoomEntryOperation() {
      return this.pendingRoomOperations.containsValue(MessageType.CREATE_ROOM)
            || this.pendingRoomOperations.containsValue(MessageType.JOIN_ROOM);
   }

   public synchronized boolean leaveRoom() {
      if (!this.roomMembership && !hasPendingRoomEntryOperation()) return false;
      RoomAuthorityCommandPort commandPort = this.roomAuthorityCommandPort;
      if (commandPort == null || !commandPort.isAvailable()) return false;
      boolean sent = this.sendRoomLifecycleOperation(MessageType.LEAVE, "{}");
      if (sent && localLanGuestResumeCredential != null) localLanClearResumeAfterLeave = true;
      return sent;
   }

   /**
    * Installs the in-process room command bridge for a local host. Transport adapters and
    * MultiplayerSetupScene must not call this until they have authenticated the host connection.
    * Guest clients continue to use a TransportRoomAuthorityCommandPort and the same wire messages.
    */
   public synchronized boolean installLocalRoomAuthorityCommandPort(LocalRoomAuthorityCommandPort port) {
      if (port == null || !port.isAvailable() || localPlayerId == null
              || !localPlayerId.equals(port.getPrincipal().getPlayerId())
              || activeTransport == null || "INTERNET".equalsIgnoreCase(activeTransport.getTransportType())
              || !isMultiplayerActive) return false;
      roomAuthorityCommandPort = port;
      roomLifecycleSession = true;
      roomLifecycleVersion = 1;
      roomMembership = false;
      roomOwnerId = null;
      roomStatus = "LOBBY";
      roomLifecycleError = null;
      roomMemberCount = 0;
      roomMaxPlayers = 0;
      roomAllReady = false;
      roomSnapshotReady = false;
      localRoomReady = false;
      roomSequence = lastSequence;
      roomSeed = authoritativeSeed == null ? 0L : authoritativeSeed;
      sessionState = SessionState.SESSION_BOUND;
      notifyRoomLobbyStateChanged();
      return true;
   }

   private void completePendingRoomHeroClassSelectionsAfterRoomState() {
      String localId = localPlayerId;
      if (localId == null) return;
      String confirmedClass = null;
      for (RoomMemberInfo member : RoomLobbyState.getMembers()) {
         if (localId.equals(member.getPlayerId())) {
            confirmedClass = member.getClassName();
            break;
         }
      }
      if (confirmedClass == null) return;
      for (Map.Entry<String, String> entry : pendingRoomHeroClassSelections.entrySet()) {
         if (confirmedClass.equals(entry.getValue())
                 && pendingRoomHeroClassSelections.remove(entry.getKey(), entry.getValue())) {
            pendingRoomOperations.remove(entry.getKey(), MessageType.HERO_SELECT);
            acknowledgedRoomOperations.remove(entry.getKey());
            cancelRoomOperationTimeout(entry.getKey());
         }
      }
      if (confirmedClass.equals(requestedRoomHeroClass)) requestedRoomHeroClass = null;
   }

   private void completePendingRoomEntryOperationsAfterRoomState() {
      if (!this.roomMembership || this.roomLifecycleVersion != 1) return;
      boolean completed = false;
      for (Map.Entry<String, MessageType> entry : this.pendingRoomOperations.entrySet()) {
         MessageType type = entry.getValue();
         if (type != MessageType.CREATE_ROOM && type != MessageType.JOIN_ROOM) continue;
         String requestId = entry.getKey();
         if (this.pendingRoomOperations.remove(requestId, type)) {
            this.acknowledgedRoomOperations.remove(requestId);
            this.cancelRoomOperationTimeout(requestId);
            completed = true;
         }
      }
      commitLocalLanResumeCredentialAfterJoin();
      if (completed) notifyRoomLobbyStateChanged();
   }

   private void commitLocalLanResumeCredentialAfterJoin() {
      LocalRoomPeerClientSession peerSession = localLanPeerSession;
      String playerId = localPlayerId;
      if (peerSession == null || playerId == null || !roomMembership
              || !peerSession.isAuthenticated()) return;
      boolean confirmedMember = false;
      for (RoomMemberInfo member : RoomLobbyState.getMembers()) {
         if (member != null && member.isConnected() && playerId.equals(member.getPlayerId())) {
            confirmedMember = true;
            break;
         }
      }
      if (!confirmedMember || !peerSession.commitResumeCredential()) return;
      String rotated = peerSession.getResumeCredential();
      if (rotated != null && rotated.matches("[A-Za-z0-9_-]{43}")) {
         localLanGuestResumePlayerId = playerId;
         localLanGuestResumeCredential = rotated;
         localLanClearResumeAfterLeave = false;
      }
   }

   public void markWorldSynchronized() {
      if (this.roomMembership && this.roomLifecycleVersion >= 1
              && this.sessionState != MultiplayerManager.SessionState.PLAYING
              && this.sessionState != MultiplayerManager.SessionState.SUSPENDED
              && this.sessionState != MultiplayerManager.SessionState.RECOVERING
              && this.sessionState != MultiplayerManager.SessionState.ENDED) {
         if (this.authoritativeSeed != null && this.roomSeed != this.authoritativeSeed) {
            this.roomLifecycleError = "ROOM_SEED_MISMATCH";
         notifyRoomLobbyStateChanged();
         } else if (this.roomSequence == this.lastSequence) {
            this.roomSnapshotReady = true;
            this.sessionState = this.localRoomReady
                    ? MultiplayerManager.SessionState.READY
                    : MultiplayerManager.SessionState.WORLD_SYNCED;
         notifyRoomLobbyStateChanged();
         }
      }
   }

   private void synchronizeRoomRemotePlayersFromRoster() {
      String localId = this.localPlayerId;
      if (localId == null || localId.isEmpty()) return;

      java.util.Set<String> activePlayerIds = new java.util.HashSet<>();
      for (RoomMemberInfo member : RoomLobbyState.getMembers()) {
         if (member == null || member.getPlayerId() == null
               || member.getPlayerId().equals(localId)) continue;

         String playerId = member.getPlayerId();
         activePlayerIds.add(playerId);
         RemotePlayer remote = this.getRemotePlayer(playerId);
         if (remote == null) {
            remote = new RemotePlayer(playerId, "Player", member.getClassName());
            this.addRemotePlayer(remote);
         } else if (!member.getClassName().equals(remote.heroClass)) {
            // Class changes invalidate the old native Hero; retain the roster record but require
            // a fresh authenticated Native bootstrap before it can become READY again.
            MessageRouter.clearRemoteHeroInstance(remote);
            remote.nativeBootstrapVerified = false;
            remote.hp = 0;
            remote.ht = 0;
            remote.pos = 0;
            remote.isAlive = true;
            remote.heroClass = member.getClassName();
         }

         remote.isReady = member.isConnected() && member.isReady();
         remote.isAlive = !"DEAD".equals(member.getState());
      }

      for (RemotePlayer remote : new java.util.ArrayList<>(this.remotePlayers.values())) {
         if (remote != null && remote.playerId != null
               && !remote.playerId.equals(localId) && !activePlayerIds.contains(remote.playerId)) {
            MessageRouter.removeRemotePlayerReplica(remote.playerId);
         }
      }
   }

   public synchronized void applyRoomState(NetworkMessage message) {
      if (message != null && message.payloadJson != null) {
         JsonValue authoritativePayload;
         try {
            authoritativePayload = new JsonReader().parse(message.payloadJson);
         } catch (RuntimeException malformedPayload) {
            this.roomLifecycleError = "INVALID_ROOM_STATE";
            notifyRoomLobbyStateChanged();
            return;
         }
         if (authoritativePayload == null || !authoritativePayload.isObject()) {
            this.roomLifecycleError = "INVALID_ROOM_STATE";
            notifyRoomLobbyStateChanged();
            return;
         }
         JsonValue incomingLifecycle = authoritativePayload.get("lifecycleVersion");
         String incomingMode = null;
         if (incomingLifecycle != null && incomingLifecycle.isNumber() && incomingLifecycle.asInt() >= 1) {
            JsonValue modeValue = authoritativePayload.get("gameMode");
            if (modeValue == null || !modeValue.isString() || modeValue.asString().trim().isEmpty()) {
               this.roomLifecycleError = "MISSING_GAME_MODE";
               notifyRoomLobbyStateChanged();
               return;
            }
            incomingMode = modeValue.asString();
            if ("SURVIVAL".equals(incomingMode)) {
               JsonValue survivalVersion = authoritativePayload.get("survivalRulesVersion");
               if (survivalVersion == null || !survivalVersion.isNumber() || survivalVersion.asInt() != 1) {
                  this.roomLifecycleError = "UNSUPPORTED_GAME_MODE";
                  notifyRoomLobbyStateChanged();
                  return;
               }
            }
            if (!canApplyAuthoritativeGameMode(incomingMode)) {
               this.roomLifecycleError = isSupportedAuthoritativeGameMode(incomingMode)
                     ? "GAME_MODE_MISMATCH" : "UNSUPPORTED_GAME_MODE";
               notifyRoomLobbyStateChanged();
               return;
            }
         }
         JsonValue incomingSeed = authoritativePayload.get("seed");
         if (incomingSeed != null && incomingSeed.isNumber() && this.authoritativeSeed != null
                 && this.authoritativeSeed.longValue() != incomingSeed.asLong()) {
            this.roomLifecycleError = "ROOM_SEED_MISMATCH";
            notifyRoomLobbyStateChanged();
            return;
         }

         RoomLobbyState.apply(message);
         if (RoomLobbyState.getError() != null) {
            this.roomLifecycleError = RoomLobbyState.getError();
            return;
         }
         this.synchronizeRoomRemotePlayersFromRoster();
         if (incomingMode != null && !applyAuthoritativeGameMode(incomingMode)) {
            this.roomLifecycleError = "GAME_MODE_MISMATCH";
            notifyRoomLobbyStateChanged();
            return;
         }
         this.roomLifecycleError = null;
         try {
            JsonValue payload = authoritativePayload;
            JsonValue lifecycle = payload.get("lifecycleVersion");
            if (lifecycle != null && lifecycle.isNumber()) {
               this.roomLifecycleVersion = lifecycle.asInt();
            }

            JsonValue created = payload.get("roomCreated");
            JsonValue closed = payload.get("roomClosed");
            JsonValue status = payload.get("roomStatus");
            JsonValue game = payload.get("gameStatus");
            JsonValue owner = payload.get("ownerId");
            JsonValue count = payload.get("memberCount");
            JsonValue capacity = payload.get("maxPlayers");
            JsonValue allReady = payload.get("allReady");
            JsonValue snapshot = payload.get("worldSnapshotReady");
            JsonValue seed = payload.get("seed");
            JsonValue sequence = payload.get("sequence");
            JsonValue members = payload.get("members");
            this.roomStatus = status != null && status.isString() ? status.asString() : "LOBBY";
            this.roomOwnerId = owner != null && owner.isString() ? owner.asString() : null;
            this.roomMemberCount = count != null && count.isNumber() ? count.asInt() : 0;
            this.roomMaxPlayers = capacity != null && capacity.isNumber() ? capacity.asInt() : 0;
            this.roomAllReady = allReady != null && allReady.isBoolean() && allReady.asBoolean();
            long previousRoomSeed = this.roomSeed;
            long previousRoomSequence = this.roomSequence;
            boolean serverSnapshotAvailable = snapshot != null && snapshot.isBoolean() && snapshot.asBoolean();
            if (!serverSnapshotAvailable) this.roomSnapshotReady = false;
            if (seed != null && seed.isNumber()) {
               this.roomSeed = seed.asLong();
               if (this.authoritativeSeed == null) this.authoritativeSeed = this.roomSeed;
            }

            if (sequence != null && sequence.isNumber()) {
               this.roomSequence = sequence.asLong();
            }
            if (previousRoomSeed != this.roomSeed || previousRoomSequence != this.roomSequence || this.roomSequence != this.lastSequence) {
               this.roomSnapshotReady = false;
            }

            this.roomMembership = false;
            this.localRoomReady = false;
            if (members != null && members.isArray()) {
               for(JsonValue member = members.child; member != null; member = member.next) {
                  JsonValue playerId = member.get("playerId");
                  if (playerId != null && playerId.isString() && playerId.asString().equals(this.localPlayerId)) {
                     this.roomMembership = true;
                     JsonValue ready = member.get("ready");
                     this.localRoomReady = ready != null && ready.isBoolean() && ready.asBoolean();
                     break;
                  }
               }
            }

            if ((closed != null && closed.isBoolean() && closed.asBoolean())
                    || "CLOSED".equals(this.roomStatus)) {
               clearLocalLanGuestResumeCredential();
               this.sessionState = MultiplayerManager.SessionState.FAILED;
               this.roomLifecycleError = "ROOM_CLOSED";
            } else if ("ENDED".equals(this.roomStatus)) {
               this.sessionState = MultiplayerManager.SessionState.ENDED;
               notifyRoomLobbyStateChanged();
               if ("SURVIVAL".equals(incomingMode)) {
                  JsonValue result = payload.get("matchResult");
                  if (result == null || !result.isObject() || !applyMatchEndResult(result.toString(), "SURVIVAL")) {
                     this.roomLifecycleError = "INVALID_MATCH_RESULT";
                     notifyRoomLobbyStateChanged();
                     return;
                  }
               }
            } else if ("SUSPENDED".equals(this.roomStatus)) {
               this.sessionState = MultiplayerManager.SessionState.SUSPENDED;
               notifyRoomLobbyStateChanged();
            } else if ("RECOVERING".equals(this.roomStatus)) {
               this.sessionState = MultiplayerManager.SessionState.RECOVERING;
               notifyRoomLobbyStateChanged();
            } else if ("PLAYING".equals(this.roomStatus)
                    && game != null && game.isString() && "PLAYING".equals(game.asString())) {
               this.sessionState = MultiplayerManager.SessionState.PLAYING;
               notifyRoomLobbyStateChanged();
            } else if ("READY".equals(this.roomStatus)) {
               this.sessionState = MultiplayerManager.SessionState.READY;
               notifyRoomLobbyStateChanged();
            } else if (!this.roomMembership) {
               this.sessionState = MultiplayerManager.SessionState.SESSION_BOUND;
            } else if (this.localRoomReady) {
               this.sessionState = MultiplayerManager.SessionState.READY;
            } else if (this.roomSnapshotReady && this.roomSequence == this.lastSequence) {
               this.sessionState = MultiplayerManager.SessionState.WORLD_SYNCED;
            } else {
               this.sessionState = MultiplayerManager.SessionState.ROOM_JOINED;
            }
            if (localLanClearResumeAfterLeave && !this.roomMembership) {
               clearLocalLanGuestResumeCredential();
            }
            if (this.roomMembership) {
               completePendingRoomHeroClassSelectionsAfterRoomState();
               if (created != null && created.isBoolean() && created.asBoolean()) {
                  completePendingRoomEntryOperationsAfterRoomState();
               }
            }
         } catch (RuntimeException var19) {
            this.roomLifecycleError = "INVALID_ROOM_STATE";
         }
         // ROOM_STATE is applied on Render after CREATE_ROOM returns. The local Host does not
         // receive a redundant Snapshot for its own world, so adopt that world only after
         // the authoritative membership projection has been applied and revalidated.
         if (this.roomLifecycleError == null && roomMembership && isLocalLanHost()
                 && isLocalLanSession() && "LOBBY".equals(roomStatus)) {
            markCurrentLocalLanHostWorldSynchronized();
         }

      }
   }

   public void applyMatchStart(NetworkMessage message) {
      if (message != null && message.payloadJson != null) {
         try {
            JsonValue payload = (new JsonReader()).parse(message.payloadJson);
            if (payload == null || !payload.isObject()) throw new IllegalArgumentException("INVALID_MATCH_START");
            JsonValue modeValue = payload.get("gameMode");
            if (modeValue != null && modeValue.isString() && "SURVIVAL".equals(modeValue.asString())) {
               JsonValue survivalVersion = payload.get("survivalRulesVersion");
               if (survivalVersion == null || !survivalVersion.isNumber() || survivalVersion.asInt() != 1) {
                  this.roomLifecycleError = "UNSUPPORTED_GAME_MODE";
                  notifyRoomLobbyStateChanged();
                  return;
               }
            }
            if (modeValue != null) {
               if (!modeValue.isString() || !canApplyAuthoritativeGameMode(modeValue.asString())) {
                  this.roomLifecycleError = modeValue.isString() && isSupportedAuthoritativeGameMode(modeValue.asString())
                        ? "GAME_MODE_MISMATCH" : "UNSUPPORTED_GAME_MODE";
                  notifyRoomLobbyStateChanged();
                  return;
               }
               if (!applyAuthoritativeGameMode(modeValue.asString())) {
                  this.roomLifecycleError = "GAME_MODE_MISMATCH";
                  notifyRoomLobbyStateChanged();
                  return;
               }
            } else if (this.roomLifecycleVersion >= 1 && !this.authoritativeGameModeResolved) {
               this.roomLifecycleError = "MISSING_GAME_MODE";
               notifyRoomLobbyStateChanged();
               return;
            }
            JsonValue status = payload.get("status");
            if ("SUSPENDED".equals(this.roomStatus) || "RECOVERING".equals(this.roomStatus)
                    || "ENDED".equals(this.roomStatus) || "CLOSED".equals(this.roomStatus)) {
               return;
            }
            if (status != null && status.isString() && "PLAYING".equals(status.asString())) {
               this.roomStatus = "PLAYING";
               this.sessionState = MultiplayerManager.SessionState.PLAYING;
               notifyRoomLobbyStateChanged();
            }
         } catch (RuntimeException var4) {
            this.roomLifecycleError = "INVALID_MATCH_START";
          notifyRoomLobbyStateChanged();
         }

      }
   }

   public String getRoomCode() {
      return this.roomCode;
   }

   public String getLocalPlayerId() {
      return this.localPlayerId;
   }

   /**
    * Consume a server-issued, player-private Deathmatch ticket by performing a native
    * SPD respawn. Inventory and run progress remain untouched; the server validates the
    * resulting native hero snapshot and consumes the ticket in the same transaction.
    */
   public synchronized void tryDeathmatchRespawn(String respawnId) {
      if (respawnId == null || !respawnId.matches("(?i)[0-9a-f-]{36}")
            || !this.canSendLegacyGameplayTransportMessage()
            || this.currentGameMode == null || !"DEATHMATCH".equals(this.currentGameMode.getModeName())
            || Dungeon.hero == null || Dungeon.level == null) return;
      if (respawnId.equals(this.pendingDeathmatchRespawnTicket)) {
         String pendingRequestId = this.pendingDeathmatchRespawnRequestId;
         NetworkMessage pendingRequest = pendingRequestId == null ? null : this.pendingActions.get(pendingRequestId);
         if (pendingRequest != null && this.activeTransport != null) {
            // The server still exposes the grant, so the exact request was not committed.
            // Re-send the immutable original envelope with the same request ID for idempotent retry.
            try { this.activeTransport.send(pendingRequest); } catch (RuntimeException ignored) { }
            return;
         }
         // A transport/session reset may have discarded the old request receipt locally.
         // Restore the pre-respawn baseline before trying the still-valid server ticket again.
         this.rollbackPendingDeathmatchRespawn();
      }
      if (Dungeon.hero.HP != 0) return;
      this.pendingDeathmatchRespawnTicket = respawnId;
      this.pendingDeathmatchRespawnRequestId = null;

      final Hero hero = Dungeon.hero;
      final int oldPos = hero.pos;
      String beforeJson = null;
      int respawnPos = -1;
      try {
         beforeJson = SPDLevelSnapshot.currentHeroStateJson();
         this.pendingDeathmatchRespawnBeforeHeroStateJson = beforeJson;
         this.pendingDeathmatchRespawnBeforePos = oldPos;
         JsonValue before = (new JsonReader()).parse(beforeJson);
         String beforeBuffs = SPDLevelSnapshot.currentCombatBuffsJson(hero);
         if (before == null || !before.isObject() || before.getInt("hp", -1) != 0
               || before.getInt("ht", 0) != hero.HT || before.getInt("pos", -1) != oldPos
               || beforeBuffs == null) throw new IllegalStateException("Invalid Deathmatch respawn pre-state");

         respawnPos = Dungeon.level.randomRespawnCell(hero);
         if (respawnPos < 0 || respawnPos >= Dungeon.level.length()
               || !Dungeon.level.passable[respawnPos]
               || (Char.hasProp(hero, Char.Property.LARGE) && !Dungeon.level.openSpace[respawnPos])) {
            throw new IllegalStateException("No native safe respawn cell is available");
         }

         hero.pos = respawnPos;
         hero.HP = hero.HT;
         hero.ready = true;
         hero.curAction = null;
         hero.lastAction = null;
         hero.live();
         Dungeon.observe();

         String afterJson = SPDLevelSnapshot.currentHeroStateJson();
         JsonValue after = (new JsonReader()).parse(afterJson);
         String afterBuffs = SPDLevelSnapshot.currentCombatBuffsJson(hero);
         if (after == null || after.getInt("hp", 0) <= 0
               || after.getInt("hp", 0) != after.getInt("ht", -1)
               || after.getInt("pos", -1) != respawnPos || afterBuffs == null) {
            throw new IllegalStateException("Native Deathmatch respawn did not produce a full-health state");
         }

         Map<String, Object> data = new HashMap<>();
         data.put("revivalKind", "DEATHMATCH_RESPAWN");
         data.put("respawnId", respawnId);
         data.put("combatDepth", Dungeon.depth);
         data.put("targetHpBefore", 0);
         data.put("targetHtBefore", before.getInt("ht", hero.HT));
         data.put("targetHp", after.getInt("hp", hero.HP));
         data.put("targetHt", after.getInt("ht", hero.HT));
         data.put("targetPosBefore", oldPos);
         data.put("targetPosAfter", respawnPos);
         data.put("targetShieldBefore", before.getInt("shielding", 0));
         data.put("targetShieldAfter", after.getInt("shielding", 0));
         data.put("targetBuffsBefore", beforeBuffs);
         data.put("targetBuffs", afterBuffs);
         data.put("ankhCountBefore", before.getInt("ankhCount", 0));
         data.put("ankhCountAfter", after.getInt("ankhCount", 0));
         data.put("blessedAnkhCountBefore", before.getInt("blessedAnkhCount", 0));
         data.put("blessedAnkhCountAfter", after.getInt("blessedAnkhCount", 0));

         String requestId = this.sendAction(NetworkActionType.REVIVE,
               NativeCombatJson.strictWriter().toJson(data), afterJson);
         if (requestId == null) throw new IllegalStateException("Deathmatch respawn action was not sent");
         this.pendingDeathmatchRespawnRequestId = requestId;
         // Keep gameplay input disabled until the server accepts PLAYER_REVIVED.
         hero.ready = false;
         if (hero.sprite != null && oldPos != respawnPos) hero.sprite.move(oldPos, respawnPos);
      } catch (RuntimeException failure) {
         int currentPos = hero.pos;
         try {
            if (beforeJson != null) WorldSnapshot.restoreRemoteHeroState(hero, beforeJson);
         } catch (RuntimeException ignored) { }
         hero.pos = oldPos;
         if (hero.sprite != null && currentPos != oldPos) hero.sprite.move(currentPos, oldPos);
         hero.HP = 0;
         hero.ready = false;
         hero.curAction = null;
         hero.lastAction = null;
         this.pendingDeathmatchRespawnTicket = null;
         this.pendingDeathmatchRespawnRequestId = null;
         this.pendingDeathmatchRespawnBeforeHeroStateJson = null;
         this.pendingDeathmatchRespawnBeforePos = -1;
         try { Dungeon.observe(); } catch (RuntimeException ignored) { }
         this.requestResync(this.getLastSequence());
      }
   }

   /** Called after the sequenced PLAYER_REVIVED event has been applied. */
   public synchronized void completeDeathmatchRespawn(String playerId) {
      if (playerId != null && playerId.equals(this.localPlayerId)) {
         this.pendingDeathmatchRespawnTicket = null;
         this.pendingDeathmatchRespawnRequestId = null;
         this.pendingDeathmatchRespawnBeforeHeroStateJson = null;
         this.pendingDeathmatchRespawnBeforePos = -1;
      }
   }

   /** Restore the locally optimistic native respawn when the server rejects its one-use grant. */
   private synchronized void rollbackPendingDeathmatchRespawn() {
      String beforeJson = this.pendingDeathmatchRespawnBeforeHeroStateJson;
      int beforePos = this.pendingDeathmatchRespawnBeforePos;
      if (Dungeon.hero != null) {
         int currentPos = Dungeon.hero.pos;
         try {
            if (beforeJson != null) WorldSnapshot.restoreRemoteHeroState(Dungeon.hero, beforeJson);
         } catch (RuntimeException ignored) { }
         if (beforePos >= 0) Dungeon.hero.pos = beforePos;
         Dungeon.hero.HP = 0;
         Dungeon.hero.ready = false;
         Dungeon.hero.curAction = null;
         Dungeon.hero.lastAction = null;
         if (Dungeon.hero.sprite != null && currentPos != Dungeon.hero.pos) {
            Dungeon.hero.sprite.move(currentPos, Dungeon.hero.pos);
         }
         try { Dungeon.observe(); } catch (RuntimeException ignored) { }
      }
      this.pendingDeathmatchRespawnTicket = null;
      this.pendingDeathmatchRespawnRequestId = null;
      this.pendingDeathmatchRespawnBeforeHeroStateJson = null;
      this.pendingDeathmatchRespawnBeforePos = -1;
   }

   private synchronized void clearRejectedDeathmatchRespawn(String requestId) {
      if (requestId != null && requestId.equals(this.pendingDeathmatchRespawnRequestId)) {
         this.rollbackPendingDeathmatchRespawn();
      }
   }

   public void beginUnblessedAnkhRevival() {
      this.clearPendingUnblessedAnkhRevival();
      if (this.isMultiplayerActive && Dungeon.hero != null && Dungeon.level != null) {
         try {
            String stateJson = SPDLevelSnapshot.currentHeroStateJson();
            JsonValue state = (new JsonReader()).parse(stateJson);
            int ankhCount = state.getInt("ankhCount", 0);
            int blessedCount = state.getInt("blessedAnkhCount", 0);
            if (state.getInt("hp", 1) != 0 || ankhCount - blessedCount < 1) {
               return;
            }

            this.pendingUnblessedAnkhBeforeHeroStateJson = stateJson;
            this.pendingUnblessedAnkhBeforeBuffsJson = SPDLevelSnapshot.currentCombatBuffsJson(Dungeon.hero);
            this.pendingUnblessedAnkhDepth = Dungeon.depth;
            this.pendingUnblessedAnkhBranch = Dungeon.branch;
            this.pendingUnblessedAnkhWasLevelLocked = Dungeon.level.locked;
         } catch (RuntimeException var5) {
            this.clearPendingUnblessedAnkhRevival();
         }

      }
   }

   public void finishPendingUnblessedAnkhRevival() {
      String beforeJson = this.pendingUnblessedAnkhBeforeHeroStateJson;
      String beforeBuffs = this.pendingUnblessedAnkhBeforeBuffsJson;
      int beforeDepth = this.pendingUnblessedAnkhDepth;
      int beforeBranch = this.pendingUnblessedAnkhBranch;
      boolean wasLevelLocked = this.pendingUnblessedAnkhWasLevelLocked;
      this.clearPendingUnblessedAnkhRevival();
      if (beforeJson != null && beforeBuffs != null && this.isMultiplayerActive && Dungeon.hero != null && Dungeon.level != null) {
         try {
            String afterJson = SPDLevelSnapshot.currentHeroStateJson();
            JsonValue before = (new JsonReader()).parse(beforeJson);
            JsonValue after = (new JsonReader()).parse(afterJson);
            if (beforeDepth != Dungeon.depth || beforeBranch != Dungeon.branch || before.getInt("ankhCount", 0) - after.getInt("ankhCount", 0) != 1 || before.getInt("blessedAnkhCount", 0) != after.getInt("blessedAnkhCount", 0) || after.getInt("hp", 0) <= 0 || after.getInt("hp", 0) != after.getInt("ht", 0)) {
               this.requestResync(this.getLastSequence());
               return;
            }

            Map<String, Object> data = new HashMap();
            data.put("revivalKind", "UNBLESSED_ANKH");
            data.put("combatDepth", Dungeon.depth);
            data.put("targetHpBefore", before.getInt("hp", 0));
            data.put("targetHtBefore", before.getInt("ht", 1));
            data.put("targetHp", after.getInt("hp", 1));
            data.put("targetHt", after.getInt("ht", 1));
            data.put("targetPosBefore", before.getInt("pos", -1));
            data.put("targetPosAfter", after.getInt("pos", -1));
            data.put("targetShieldBefore", before.getInt("shielding", 0));
            data.put("targetShieldAfter", after.getInt("shielding", 0));
            data.put("targetBuffsBefore", beforeBuffs);
            data.put("targetBuffs", SPDLevelSnapshot.currentCombatBuffsJson(Dungeon.hero));
            data.put("ankhCountBefore", before.getInt("ankhCount", 0));
            data.put("ankhCountAfter", after.getInt("ankhCount", 0));
            data.put("blessedAnkhCountBefore", before.getInt("blessedAnkhCount", 0));
            data.put("blessedAnkhCountAfter", after.getInt("blessedAnkhCount", 0));
            data.put("heaps", (new Json()).fromJson(ArrayList.class, SPDLevelSnapshot.currentHeapsJson()));
            data.put("levelWasLocked", wasLevelLocked);
            this.sendAction(NetworkActionType.REVIVE, NativeCombatJson.strictWriter().toJson(data), afterJson);
         } catch (RuntimeException var10) {
            this.requestResync(this.getLastSequence());
         }

      }
   }

   private void clearPendingUnblessedAnkhRevival() {
      this.pendingUnblessedAnkhBeforeHeroStateJson = null;
      this.pendingUnblessedAnkhBeforeBuffsJson = null;
      this.pendingUnblessedAnkhDepth = -1;
      this.pendingUnblessedAnkhBranch = -1;
      this.pendingUnblessedAnkhWasLevelLocked = false;
   }

   public String getSessionToken() {
      return this.sessionToken;
   }

   public long getLastSequence() {
      return this.lastSequence;
   }

   public boolean hasPendingResync() {
      return this.lastResyncRequestedSequence >= 0L;
   }

   public boolean commitAppliedSequence(long sequence) {
      if (sequence > this.lastSequence && sequence == this.lastSequence + 1L) {
         this.lastSequence = sequence;
         return true;
      } else {
         return false;
      }
   }

   public boolean rollbackAppliedSequence(long sequence, long previousSequence) {
      if (this.lastSequence == sequence && previousSequence == sequence - 1L) {
         this.lastSequence = previousSequence;
         return true;
      } else {
         return false;
      }
   }

   public void updateLastSequence(long seq) {
      if (seq > this.lastSequence) {
         this.lastSequence = seq;
      }

   }

   public void markSnapshotApplied(long seq) {
      if (seq > this.lastSequence) {
         this.lastSequence = seq;
      }

      this.lastResyncRequestedSequence = -1L;
   }

   public void requestResync(long rejectedSnapshotSequence) {
      if (this.canSendLegacyGameplayTransportMessage()) {
         long rejectedSequence = rejectedSnapshotSequence < 0L ? this.lastSequence : rejectedSnapshotSequence;
         if (this.lastResyncRequestedSequence != rejectedSequence) {
            this.lastResyncRequestedSequence = rejectedSequence;
            NetworkMessage msg = new NetworkMessage();
            msg.messageType = MessageType.RESYNC;
            msg.senderId = this.localPlayerId;
            msg.requestId = UUID.randomUUID().toString();
            msg.payloadJson = "{\"lastSequence\":" + this.lastSequence + ",\"rejectedSnapshotSequence\":" + rejectedSequence + "}";
            this.activeTransport.send(msg);
         }
      }
   }

   public Map<String, RemotePlayer> getRemotePlayers() {
      return Collections.unmodifiableMap(this.remotePlayers);
   }

   public void addRemotePlayer(RemotePlayer player) {
      if (this.activeTransport != null && "BLUETOOTH".equalsIgnoreCase(this.activeTransport.getTransportType()) && this.remotePlayers.size() >= 1) {
         throw new IllegalStateException("Bluetooth multiplayer allows only 2 players max.");
      } else {
         this.remotePlayers.put(player.playerId, player);
      }
   }

   public void removeRemotePlayer(String playerId) {
      this.remotePlayers.remove(playerId);
   }

   public RemotePlayer getRemotePlayer(String playerId) {
      return (RemotePlayer)this.remotePlayers.get(playerId);
   }

   public String getPlayerIdForHero(Hero hero) {
      if (hero == null) {
         return null;
      } else if (hero == Dungeon.hero) {
         return this.localPlayerId;
      } else {
         for(RemotePlayer player : this.remotePlayers.values()) {
            if (player != null && player.heroInstance == hero) {
               return player.playerId;
            }
         }

         return null;
      }
   }

   public Hero getHeroForPlayerId(String playerId) {
      if (playerId != null && !playerId.isEmpty()) {
         if (playerId.equals(this.localPlayerId)) {
            return Dungeon.hero;
         } else {
            RemotePlayer player = (RemotePlayer)this.remotePlayers.get(playerId);
            return player == null ? null : player.heroInstance;
         }
      } else {
         return null;
      }
   }

   public String getServerEntityId(int localActorId) {
      return (String)this.actorToServerEntityId.get(localActorId);
   }

   public Integer getLocalActorIdForServerEntity(String entityId) {
      return entityId == null ? null : (Integer)this.serverEntityIdToActor.get(entityId);
   }

   public void registerServerEntityId(int localActorId, String entityId) {
      if (localActorId >= 0 && entityId != null && entityId.length() >= 8 && entityId.length() <= 80) {
         String oldEntity = (String)this.actorToServerEntityId.put(localActorId, entityId);
         if (oldEntity != null && !oldEntity.equals(entityId)) {
            this.serverEntityIdToActor.remove(oldEntity, localActorId);
         }

         Integer oldActor = (Integer)this.serverEntityIdToActor.put(entityId, localActorId);
         if (oldActor != null && oldActor != localActorId) {
            this.actorToServerEntityId.remove(oldActor, entityId);
         }

      }
   }

   public void removeServerEntityIdForActor(int localActorId) {
      String entityId = (String)this.actorToServerEntityId.remove(localActorId);
      if (entityId != null) {
         this.serverEntityIdToActor.remove(entityId, localActorId);
      }

   }

   public void handleServerEntityAck(NetworkMessage message) {
      if (message != null && message.payloadJson != null) {
         try {
            JsonValue payload = (new JsonReader()).parse(message.payloadJson);
            JsonValue turnCounter = payload == null ? null : payload.get("nativeWorldTurnCounter");
            if (turnCounter != null && turnCounter.isNumber() && turnCounter.asLong() >= 0L) {
               this.nativeWorldTurnCounter = Math.max(this.nativeWorldTurnCounter, turnCounter.asLong());
            }

            Long rebaseTerm = message.requestId == null ? null : (Long)this.publisherRebaseRequests.remove(message.requestId);
            if (rebaseTerm != null && rebaseTerm == this.levelPublisherTerm && this.levelPublisher) {
               this.publisherRebaseSentTerm = this.levelPublisherTerm;
            }

            if (message.requestId != null) {
               this.pendingActions.remove(message.requestId);
            }

            JsonValue entities = payload == null ? null : payload.get("entities");
            if (entities == null || !entities.isArray()) {
               return;
            }

            for(JsonValue entity = entities.child; entity != null; entity = entity.next) {
               JsonValue mobId = entity.get("mobId");
               JsonValue entityId = entity.get("entityId");
               if (mobId != null && mobId.isNumber() && entityId != null && entityId.isString()) {
                  this.registerServerEntityId(mobId.asInt(), entityId.asString());
               }
            }
         } catch (RuntimeException var9) {
         }

      }
   }

   public String sendAction(NetworkActionType actionType, String actionDetailsJson) {
      if (!this.canSendLegacyGameplayTransportMessage()) return null;
      return this.sendAction(actionType, actionDetailsJson, SPDLevelSnapshot.currentHeroStateJson());
   }

   public String sendAction(NetworkActionType actionType, String actionDetailsJson, String nativeHeroStateJson) {
      if (this.canSendLegacyGameplayTransportMessage() && actionType != null && actionDetailsJson != null) {
         if (actionType == NetworkActionType.SYNC_MOB_STATE && NativeHeroBuffTickPublisher.shouldBufferLifeLinkMobDamage(actionDetailsJson)) {
            return null;
         } else {
            if (actionType == NetworkActionType.SYNC_HERO_STATE) {
               String batchedDeath = NativeHeroBuffTickPublisher.enrichLethalPoisonEnvironmentDamage(actionDetailsJson);
               if (batchedDeath != null) {
                  actionDetailsJson = batchedDeath;
               }
            }

            NetworkMessage msg = new NetworkMessage();
            msg.messageType = MessageType.ACTION;
            msg.senderId = this.localPlayerId;
            msg.requestId = UUID.randomUUID().toString();
            String heroStateJson = nativeHeroStateJson == null ? "" : nativeHeroStateJson;
            msg.payloadJson = "{\"action\":\"" + actionType.name() + "\", \"data\":" + actionDetailsJson + ",\"heroStateJson\":" + (new Json()).toJson(heroStateJson) + "}";
            this.pendingActions.put(msg.requestId, msg);
            this.activeTransport.send(msg);
            return msg.requestId;
         }
      } else {
         return null;
      }
   }

   public void publishNativeWorldMutation(String actionRequestId, String actionName, int from, int targetPos) {
      this.publishNativeWorldMutation(actionRequestId, actionName, from, targetPos, (String)null);
   }

   public void publishNativeWorldMutation(String actionRequestId, String actionName, int from, int targetPos, String nativeMutationDetailsJson) {
      if (this.canSendLegacyGameplayTransportMessage() && actionRequestId != null && !actionRequestId.isEmpty() && Dungeon.level != null && Dungeon.branch == 0 && actionName != null) {
         String snapshot = SPDLevelSnapshot.currentLevelJson();
         if (snapshot != null && snapshot.length() >= 2 && snapshot.charAt(snapshot.length() - 1) == '}') {
            String var10000 = snapshot.substring(0, snapshot.length() - 1);
            String mutation = var10000 + ",\"nativeWorldMutation\":true,\"nativeMutationAction\":" + (new Json()).toJson(actionName) + ",\"nativeMutationRequestId\":" + (new Json()).toJson(actionRequestId) + ",\"nativeMutationFrom\":" + from + ",\"nativeMutationTargetPos\":" + targetPos + (nativeMutationDetailsJson != null && nativeMutationDetailsJson.startsWith("{") && nativeMutationDetailsJson.endsWith("}") ? ",\"nativeMutationDetails\":" + nativeMutationDetailsJson : "") + "}";
            NetworkMessage message = new NetworkMessage();
            message.messageType = MessageType.LEVEL_DATA;
            message.senderId = this.localPlayerId;
            message.requestId = UUID.randomUUID().toString();
            message.payloadJson = mutation;
            this.pendingActions.put(message.requestId, message);
            this.activeTransport.send(message);
         } else {
            this.requestResync(this.lastSequence);
         }
      }
   }

   public void sendLevelReady() {
      if (this.canSendLegacyGameplayTransportMessage() && Dungeon.level != null && Dungeon.branch == 0) {
         NetworkMessage message = new NetworkMessage();
         message.messageType = MessageType.LEVEL_READY;
         message.senderId = this.localPlayerId;
         message.requestId = UUID.randomUUID().toString();
         String heroStateJson = SPDLevelSnapshot.currentHeroStateJson();
         message.payloadJson = "{\"depth\":" + Dungeon.depth + ",\"branch\":" + Dungeon.branch + ",\"seed\":" + Dungeon.seedCurDepth() + ",\"heroStateJson\":" + (new Json()).toJson(heroStateJson) + "}";
         this.activeTransport.send(message);
      }
   }

   public void sendAuthorityAction(String requestId, NetworkActionType actionType, String actionDetailsJson, String heroStateJson) {
      if (this.canSendLegacyGameplayTransportMessage() && requestId != null && !requestId.isEmpty()) {
         NetworkMessage msg = new NetworkMessage();
         msg.messageType = MessageType.ACTION;
         msg.senderId = this.localPlayerId;
         msg.requestId = requestId;
         msg.payloadJson = "{\"action\":\"" + actionType.name() + "\",\"data\":" + actionDetailsJson + ",\"heroStateJson\":" + (new Json()).toJson(heroStateJson) + "}";
         this.pendingActions.put(requestId, msg);
         this.activeTransport.send(msg);
      }
   }

   /**
    * Binds the host-selected native Dungeon seed to a local (non-Internet) room session.
    * This must run on the game thread before CREATE_ROOM; guests receive the same value from
    * ROOM_STATE and never choose their own seed.
    */
   synchronized boolean canPrepareLocalAuthorityHostSeed() {
      return isMultiplayerActive && activeTransport != null
              && !"INTERNET".equalsIgnoreCase(activeTransport.getTransportType())
              && activeTransport.isConnected() && sessionState == SessionState.TRANSPORT_CONNECTED
              && createRoomOnConnect && !roomMembership
              && localPlayerId != null && !localPlayerId.trim().isEmpty()
              && (authoritativeSeed == null || authoritativeSeed.longValue() == Dungeon.seed);
   }

   synchronized boolean setLocalAuthoritySeed(long seed) {
      if (!canPrepareLocalAuthorityHostSeed()) return false;
      if (authoritativeSeed != null && authoritativeSeed.longValue() != seed) return false;
      authoritativeSeed = seed;
      Dungeon.seed = seed;
      return true;
   }

   synchronized Long getAuthoritativeSeed() {
      return authoritativeSeed;
   }

   /**
    * Submits one authenticated, adjacent Native MOVE from a LAN guest. The local Hero action is
    * held before actMove(), so no optimistic position/cooldown/world mutation occurs on this peer.
    */
   synchronized boolean submitLocalLanNativeMoveStep(Hero hero, HeroAction.Move action) {
      if (hero == null || action == null || hero.curAction != action) return false;
      int actionDestination = action.dst;
      if (!isLocalLanSession() || localLanHostAuthority != null
              || activeTransport == null || !activeTransport.isConnected()
              || !isMultiplayerActive || sessionState != SessionState.PLAYING
              || !roomMembership || !roomSnapshotReady || !"PLAYING".equals(roomStatus)
              || floorTransitionPending || roomLifecycleVersion != 1 || hasPendingResync()) {
         return false;
      }

      PendingLocalLanNativeMove existing = pendingLocalLanNativeMove;
      if (existing != null) {
         if (existing.sessionGeneration == sessionGeneration) return true;
         clearPendingLocalLanNativeMove();
      }

      LocalRoomPeerClientSession peerSession = localLanPeerSession;
      RoomAuthorityCommandPort commandPort = roomAuthorityCommandPort;
      Long runSeed = authoritativeSeed;
      Level level = Dungeon.level;
      String playerId = localPlayerId;
      String publisherId = levelPublisherId;
      long publisherTerm = levelPublisherTerm;
      long expectedSequence = lastSequence;
      long levelSeed = level == null ? 0L : Dungeon.seedCurDepth();

      if (hero == null || hero != Dungeon.hero || level == null
              || !(activeTransport instanceof LANTransport)
              || peerSession == null || !peerSession.isAuthenticated()
              || !(commandPort instanceof AuthenticatedTransportRoomAuthorityCommandPort)
              || !commandPort.isAvailable()
              || playerId == null || playerId.trim().isEmpty()
              || runSeed == null || runSeed.longValue() < 0L || roomSeed != runSeed.longValue()
              || publisherId == null || publisherId.trim().isEmpty() || publisherTerm < 0L
              || expectedSequence < 0L || expectedSequence >= 9007199254740991L
              || Dungeon.branch != 0 || Dungeon.depth < 1 || level.locked) {
         return false;
      }

      int nextPosition = LocalLanNativeMoveStep.resolveNextStep(hero, level, actionDestination);
      if (nextPosition < 0) return false;

      NativeMoveStepPreflight.Rejection preflight =
              NativeMoveStepPreflight.evaluate(hero, level, nextPosition);
      if (preflight != NativeMoveStepPreflight.Rejection.NONE) {
         roomLifecycleError = "LOCAL_NATIVE_MOVE_PREFLIGHT_" + preflight.name();
         notifyRoomLobbyStateChanged();
         return false;
      }

      String requestId = UUID.randomUUID().toString();
      Json json = new Json();
      String payload = "{\"expectedSeed\":" + runSeed
              + ",\"expectedLevelSeed\":" + levelSeed
              + ",\"expectedDepth\":" + Dungeon.depth
              + ",\"expectedBranch\":" + Dungeon.branch
              + ",\"expectedPublisherId\":" + json.toJson(publisherId)
              + ",\"expectedPublisherTerm\":" + publisherTerm
              + ",\"fromPosition\":" + hero.pos
              + ",\"targetPosition\":" + nextPosition + "}";

      NetworkMessage request = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST, payload);
      request.requestId = requestId;
      request.senderId = playerId;
      request.sequence = expectedSequence;

      completedLocalLanNativeMoveGeneration = -1L;
      completedLocalLanNativeMoveDestination = -1;
      completedLocalLanNativeMoveAction = null;

      PendingLocalLanNativeMove pending = new PendingLocalLanNativeMove(
              requestId, sessionGeneration, playerId, expectedSequence, runSeed.longValue(), levelSeed,
              Dungeon.depth, Dungeon.branch, publisherId, publisherTerm,
              hero.pos, nextPosition, actionDestination, action, level);
      pendingLocalLanNativeMove = pending;
      roomLifecycleError = null;
      pending.timeoutTask = SESSION_SCHEDULER.schedule(() -> {
         Runnable timeout = () -> markLocalLanNativeMoveStalled(
                 pending, "LOCAL_NATIVE_MOVE_RESPONSE_TIMEOUT");
         if (com.badlogic.gdx.Gdx.app == null || Game.isOnRenderThread()) {
            timeout.run();
         } else {
            Game.runOnRenderThread(new Callback() {
               @Override public void call() { timeout.run(); }
            });
         }
      }, LOCAL_LAN_NATIVE_MOVE_RESPONSE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
      notifyRoomLobbyStateChanged();

      try {
         commandPort.send(request);
      } catch (RuntimeException sendFailure) {
         // The transport may have accepted bytes before surfacing a failure. Never retry a
         // potentially committed request with a new ID; hold this Hero until the session is reset.
         markLocalLanNativeMoveStalled(pending, "LOCAL_NATIVE_MOVE_SEND_UNCERTAIN");
      }
      return true;
   }

   private synchronized void markLocalLanNativeMoveStalled(
           PendingLocalLanNativeMove pending, String errorCode) {
      if (pending == null || pendingLocalLanNativeMove != pending
              || pending.sessionGeneration != sessionGeneration) return;
      pending.stalled = true;
      completedLocalLanNativeMoveGeneration = -1L;
      completedLocalLanNativeMoveDestination = -1;
      completedLocalLanNativeMoveAction = null;

      if (pending.timeoutTask != null) {
         pending.timeoutTask.cancel(false);
         pending.timeoutTask = null;
      }
      roomLifecycleError = errorCode;
      notifyRoomLobbyStateChanged();
   }

   /** Handles only a recipient-authenticated ERROR for the exact outstanding request ID. */
   void handleLocalLanNativeMoveError(NetworkMessage message) {
      if (message == null || message.requestId == null) return;
      PendingLocalLanNativeMove pending = pendingLocalLanNativeMove;
      if (pending == null || !pending.requestId.equals(message.requestId)
              || pending.sessionGeneration != sessionGeneration) return;

      String errorCode = "NATIVE_MOVE_REJECTED";
      try {
         JsonValue payload = message.payloadJson == null ? null : new JsonReader().parse(message.payloadJson);
         JsonValue error = payload == null ? null : payload.get("error");
         if (error != null && error.isString()
                 && error.asString().matches("[A-Z0-9_]{1,96}")) {
            errorCode = error.asString();
         }
      } catch (RuntimeException ignored) {
         // An authenticated but malformed denial still stalls; it never unlocks local movement.
      }

      final String deniedCode = errorCode;
      Runnable reject = () -> markLocalLanNativeMoveStalled(
              pending, "LOCAL_NATIVE_MOVE_REJECTED:" + deniedCode);
      if (com.badlogic.gdx.Gdx.app == null || Game.isOnRenderThread()) {
         reject.run();
      } else {
         Game.runOnRenderThread(new Callback() {
            @Override public void call() { reject.run(); }
         });
      }
   }

   /**
    * Correlates the recipient-bound ACTION_ACCEPTED receipt before the generic sequence handler
    * can discard it as an already-applied duplicate. Its exact request ID and movement tuple are
    * the proof that this is the response to this guest's one outstanding command.
    */
   void onLocalLanNativeMoveAccepted(NetworkMessage message) {
      if (message == null || message.messageType != MessageType.ACTION_ACCEPTED
              || message.requestId == null) return;
      PendingLocalLanNativeMove pending = pendingLocalLanNativeMove;
      if (pending == null || !pending.requestId.equals(message.requestId)
              || pending.sessionGeneration != sessionGeneration) return;

      Runnable validate = () -> {
         synchronized (MultiplayerManager.this) {
            if (pendingLocalLanNativeMove != pending || pending.stalled
                    || pending.sessionGeneration != sessionGeneration) return;
            if (!Game.isOnRenderThread() || hasPendingResync()
                    || message.sequence != pending.expectedSequence + 1L
                    || !"SERVER".equals(message.senderId)) {
               markLocalLanNativeMoveStalled(pending, "LOCAL_NATIVE_MOVE_ACCEPTED_RECEIPT_INVALID");
               return;
            }

            try {
               JsonValue payload = message.payloadJson == null
                       ? null : new JsonReader().parse(message.payloadJson);
               JsonValue action = payload == null ? null : payload.get("action");
               String status = payload == null || payload.get("status") == null
                       ? "" : payload.getString("status", "");
               String eventType = payload == null || payload.get("eventType") == null
                       ? "" : payload.getString("eventType", "");
               if (payload == null || !payload.isObject()
                       || !"ACCEPTED".equals(status) || !"PLAYER_MOVED".equals(eventType)
                       || action == null || !action.isObject()
                       || !pending.expectedPlayerId.equals(action.getString("playerId", ""))
                       || action.getInt("fromPos", -1) != pending.sourcePosition
                       || action.getInt("pos", -1) != pending.targetPosition) {
                  markLocalLanNativeMoveStalled(pending, "LOCAL_NATIVE_MOVE_ACCEPTED_RECEIPT_MISMATCH");
                  return;
               }
            } catch (RuntimeException malformedReceipt) {
               markLocalLanNativeMoveStalled(pending, "LOCAL_NATIVE_MOVE_ACCEPTED_RECEIPT_MALFORMED");
               return;
            }

            pending.acceptedReceiptReceived = true;
            completeLocalLanNativeMoveAfterSnapshot(pending);
         }
      };

      if (Game.isOnRenderThread()) {
         validate.run();
      } else {
         Game.runOnRenderThread(new Callback() {
            @Override public void call() { validate.run(); }
         });
      }
   }

   /** Called only after a complete authority Snapshot has been restored on Render. */
   synchronized void onLocalLanNativeMoveSnapshotApplied(long snapshotSequence) {
       PendingLocalLanHostNativeMove hostPending = pendingLocalLanHostNativeMove;
       if (hostPending != null && hostPending.sessionGeneration == sessionGeneration) {
          if (hostPending.stalled) return;
          NativeMoveTransaction.Request hostRequest = hostPending.request;
          if (hostRequest == null) return;
          long expectedHostSnapshotSequence = hostRequest.expectedSequence + 1L;
          if (snapshotSequence < expectedHostSnapshotSequence) return;
          if (snapshotSequence > expectedHostSnapshotSequence) {
             roomLifecycleError = "LOCAL_NATIVE_HOST_MOVE_SNAPSHOT_SEQUENCE_MISMATCH";
             notifyRoomLobbyStateChanged();
             return;
          }
          if (!Game.isOnRenderThread()) {
             Game.runOnRenderThread(new Callback() {
                @Override public void call() {
                   synchronized (MultiplayerManager.this) {
                      onLocalLanNativeMoveSnapshotApplied(snapshotSequence);
                   }
                }
             });
             return;
          }

          Hero hostHero = Dungeon.hero;
          Long hostRunSeed = authoritativeSeed;
          if (hostHero == null || hostHero != hostPending.actor
                  || !hostPending.playerId.equals(localPlayerId)
                  || Dungeon.level != hostPending.level
                  || Dungeon.depth != hostRequest.expectedDepth
                  || Dungeon.branch != hostRequest.expectedBranch
                  || hostHero.pos != hostPending.targetPosition
                  || hostHero.curAction != hostPending.action
                  || hostPending.action.dst != hostPending.actionDestination
                  || lastSequence != expectedHostSnapshotSequence
                  || hostRunSeed == null || hostRunSeed.longValue() != hostRequest.expectedSeed
                  || Dungeon.seedCurDepth() != hostRequest.expectedLevelSeed
                  || !hostRequest.expectedPublisherId.equals(levelPublisherId)
                  || hostRequest.expectedPublisherTerm != levelPublisherTerm) {
             roomLifecycleError = "LOCAL_NATIVE_HOST_MOVE_RECONCILIATION_MISMATCH";
             notifyRoomLobbyStateChanged();
             return;
          }

          cancelLocalLanNativeHostMoveTimeout(hostPending);
          pendingLocalLanHostNativeMove = null;
          if (hostHero.pos == hostPending.actionDestination) {
             completedLocalLanHostNativeMoveGeneration = sessionGeneration;
             completedLocalLanHostNativeMoveDestination = hostPending.actionDestination;
             completedLocalLanHostNativeMoveAction = hostPending.action;
          } else {
             completedLocalLanHostNativeMoveGeneration = -1L;
             completedLocalLanHostNativeMoveDestination = -1;
             completedLocalLanHostNativeMoveAction = null;
          }
          if (roomLifecycleError != null
                  && roomLifecycleError.startsWith("LOCAL_NATIVE_HOST_MOVE_")) {
             roomLifecycleError = null;
          }
          hostHero.next();
          notifyRoomLobbyStateChanged();
          return;
       }
      PendingLocalLanNativeMove pending = pendingLocalLanNativeMove;
      if (pending == null || pending.stalled
              || pending.sessionGeneration != sessionGeneration) return;

      long expectedSnapshotSequence = pending.expectedSequence + 1L;
      if (snapshotSequence < expectedSnapshotSequence) return;
      if (snapshotSequence > expectedSnapshotSequence) {
         markLocalLanNativeMoveStalled(pending, "LOCAL_NATIVE_MOVE_SNAPSHOT_SEQUENCE_MISMATCH");
         return;
      }

      pending.snapshotApplied = true;
      completeLocalLanNativeMoveAfterSnapshot(pending);
   }

   /**
    * Releases the paused Hero scheduler turn only after both independent authority signals have
    * arrived and the restored local Hero, action destination, world identity and sequence agree.
    */
   private synchronized void completeLocalLanNativeMoveAfterSnapshot(
           PendingLocalLanNativeMove pending) {
      if (pending == null || pendingLocalLanNativeMove != pending || pending.stalled
              || !pending.acceptedReceiptReceived || !pending.snapshotApplied) return;
      if (!Game.isOnRenderThread()) {
         Game.runOnRenderThread(new Callback() {
            @Override public void call() {
               synchronized (MultiplayerManager.this) {
                  completeLocalLanNativeMoveAfterSnapshot(pending);
               }
            }
         });
         return;
      }

      Hero hero = Dungeon.hero;
      Long runSeed = authoritativeSeed;
      if (hero == null || !pending.expectedPlayerId.equals(localPlayerId)
              || Dungeon.level != pending.level
              || Dungeon.depth != pending.expectedDepth
              || Dungeon.branch != pending.expectedBranch
              || hero.pos != pending.targetPosition
              || hero.curAction != pending.originalAction
              || pending.originalAction.dst != pending.actionDestination
              || lastSequence != pending.expectedSequence + 1L
              || runSeed == null || runSeed.longValue() != pending.expectedRunSeed
              || Dungeon.seedCurDepth() != pending.expectedLevelSeed
              || !pending.expectedPublisherId.equals(levelPublisherId)
              || pending.expectedPublisherTerm != levelPublisherTerm) {
         markLocalLanNativeMoveStalled(pending, "LOCAL_NATIVE_MOVE_RECONCILIATION_MISMATCH");
         return;
      }

      pendingLocalLanNativeMove = null;
      if (hero.pos == pending.actionDestination) {
         completedLocalLanNativeMoveGeneration = sessionGeneration;
         completedLocalLanNativeMoveDestination = pending.actionDestination;
         completedLocalLanNativeMoveAction = pending.originalAction;
      } else {
         completedLocalLanNativeMoveGeneration = -1L;
         completedLocalLanNativeMoveDestination = -1;
         completedLocalLanNativeMoveAction = null;

          }
      if (pending.timeoutTask != null) {
         pending.timeoutTask.cancel(false);
         pending.timeoutTask = null;
      }
      if (roomLifecycleError != null
              && roomLifecycleError.startsWith("LOCAL_NATIVE_MOVE_")) {
         roomLifecycleError = null;
      }

      // Hero.act() deliberately returned false before actMove(), leaving Actor.current on Hero.
      // Clear that scheduler reservation now so GameScene.update() can wake Actor.process().
      hero.next();
      notifyRoomLobbyStateChanged();
   }

   /**
    * Consumes the single-use permission created by an authority-confirmed final step. Without
    * this proof, a Move whose destination already equals the local Hero position remains blocked.
    */
   static boolean matchesLocalLanNativeMoveCompletionAction(
           Hero hero, HeroAction candidate, HeroAction.Move originalAction, int destination) {
      return hero != null && candidate != null && originalAction != null
              && candidate == originalAction && hero.curAction == originalAction
              && originalAction.dst == destination && hero.pos == destination;
   }

   synchronized boolean consumeLocalLanNativeMoveCompletion(Hero hero, HeroAction action) {
      if (completedLocalLanNativeMoveGeneration == -1L) return false;
      boolean allowed = hero != null && hero == Dungeon.hero && isLocalLanSession()
              && localLanHostAuthority == null
              && completedLocalLanNativeMoveGeneration == sessionGeneration
              && action instanceof HeroAction.Move
              && completedLocalLanNativeMoveDestination >= 0
              && matchesLocalLanNativeMoveCompletionAction(hero, action,
                      completedLocalLanNativeMoveAction, completedLocalLanNativeMoveDestination);
      // A changed action, destination, hero, host role or session invalidates the one-shot proof.
      completedLocalLanNativeMoveGeneration = -1L;
      completedLocalLanNativeMoveDestination = -1;
      completedLocalLanNativeMoveAction = null;

      return allowed;
   }

   /** Avoids snapping over the accepted client Hero tween while restoring that exact move's Snapshot. */
   synchronized boolean shouldPreserveLocalLanNativeMoveTween(long snapshotSequence, int position) {
      PendingLocalLanNativeMove pending = pendingLocalLanNativeMove;
      if (pending != null && !pending.stalled
              && pending.sessionGeneration == sessionGeneration
              && snapshotSequence == pending.expectedSequence + 1L
              && position == pending.targetPosition
              && Dungeon.hero != null && Dungeon.hero.pos == position
              && Dungeon.hero.sprite != null && Dungeon.hero.sprite.isMoving) return true;
      PendingLocalLanHostNativeMove hostPending = pendingLocalLanHostNativeMove;
      NativeMoveTransaction.Request hostRequest = hostPending == null ? null : hostPending.request;
      return hostPending != null && hostRequest != null
              && hostPending.sessionGeneration == sessionGeneration
              && snapshotSequence == hostRequest.expectedSequence + 1L
              && position == hostPending.targetPosition
              && Dungeon.hero == hostPending.actor && Dungeon.hero.pos == position
              && Dungeon.hero.sprite != null && Dungeon.hero.sprite.isMoving;
   }

   public void applyAuthoritativeSeed() {
      if (this.isMultiplayerActive && this.authoritativeSeed != null) {
         Dungeon.seed = this.authoritativeSeed;
      }

   }

   public void publishCurrentLevel() {
      if (this.canSendLegacyGameplayTransportMessage() && this.levelPublisher && Dungeon.level != null && Dungeon.branch == 0) {
         String levelKey = Dungeon.seed + ":" + Dungeon.branch + ":" + Dungeon.depth;
         if (!levelKey.equals(this.lastPublishedLevelKey) || this.floorTransitionPending) {
            String snapshot = SPDLevelSnapshot.currentLevelJson();
            if (snapshot != null) {
               NetworkMessage msg = new NetworkMessage();
               msg.messageType = MessageType.LEVEL_DATA;
               msg.senderId = this.localPlayerId;
               msg.requestId = UUID.randomUUID().toString();
               msg.payloadJson = snapshot;
               this.activeTransport.send(msg);
               this.lastPublishedLevelKey = levelKey;
            }
         }
      }
   }

   public synchronized void publishNativeWorldActorResult(Actor actor) {
      if (this.canSendLegacyGameplayTransportMessage() && this.levelPublisher && Dungeon.level != null && Actor.isMultiplayerSharedActor(actor)) {
         long nextCounter = this.nativeWorldTurnCounter + 1L;
         String snapshot = SPDLevelSnapshot.currentNativeWorldTurnJson(actor, nextCounter);
         if (snapshot != null && !snapshot.isEmpty()) {
            NetworkMessage message = new NetworkMessage();
            message.messageType = MessageType.LEVEL_DATA;
            message.senderId = this.localPlayerId;
            message.requestId = UUID.randomUUID().toString();
            message.payloadJson = snapshot;
            this.nativeWorldTurnCounter = nextCounter;
            this.pendingActions.put(message.requestId, message);
            this.activeTransport.send(message);
         }
      }
   }

   public void sendReconnect() {
      if (this.canSendLegacyGameplayTransportMessage() && this.sessionToken != null) {
         NetworkMessage msg = new NetworkMessage();
         msg.messageType = MessageType.RECONNECT;
         msg.senderId = this.localPlayerId;
         msg.requestId = UUID.randomUUID().toString();
         msg.payloadJson = "{\"lastSequence\":" + this.lastSequence + "}";
         this.activeTransport.send(msg);
      }
   }

   public synchronized void onConnected() {
      if (this.sessionToken != null) {
         this.sessionState = MultiplayerManager.SessionState.RECONNECTING;
         this.sendReconnect();
      } else {
         // A transport connection or LAN listener is not proof of room membership. Every
         // transport remains at this gate until lifecycle-v1 ROOM_STATE confirms membership.
         this.sessionState = MultiplayerManager.SessionState.TRANSPORT_CONNECTED;
         if (activeTransport == localLanHostTransport && createRoomOnConnect
                 && !activateLocalLanHost()) {
            failInitialSession("LOCAL_ROOM_HOST_ACTIVATION_FAILED");
         }
      }
   }

   public synchronized void onDisconnected(String reason) {
      if (sessionToken != null) {
         cancelSessionHandshakeTimeout();
         reconnectHandshakePending = false;
         scheduleReconnectRetry(reason == null ? "RECONNECT_DISCONNECTED" : reason);
         return;
      }
      failInitialSession(reason == null ? "CONNECTION_CLOSED_BEFORE_SESSION" : reason);
   }
   public synchronized void onMessageReceived(NetworkMessage message) {
      if (message != null && !localLanProcessingVerifiedDelivery
              && handleLocalLanGuestAuthenticationMessage(message)) return;
      if (message != null) {
         if (this.isMultiplayerActive || message.messageType == MessageType.SESSION && this.sessionState == MultiplayerManager.SessionState.TRANSPORT_CONNECTED) {
            if (message.messageType == MessageType.ERROR && message.payloadJson != null && message.payloadJson.contains("\"SESSION_REPLACED\"")) {
               this.endSession();
            } else {
               if (message.messageType == MessageType.EVENT_BATCH && message.payloadJson != null) {
                  try {
                     JsonValue events = (new JsonReader()).parse(message.payloadJson);
                     if (events != null && events.isArray()) {
                        for(JsonValue event = events.child; event != null; event = event.next) {
                           JsonValue action = event.get("action");
                           if (action == null || !action.isObject()) {
                              JsonValue stored = event.get("payload");
                              if (stored != null && stored.isString()) {
                                 action = (new JsonReader()).parse(stored.asString());
                              } else if (stored != null && stored.isObject()) {
                                 action = stored;
                              }
                           }

                           JsonValue combatRequestId = action == null ? null : action.get("combatRequestId");
                           if (combatRequestId != null && combatRequestId.isString()) {
                              this.pendingActions.remove(combatRequestId.asString());
                           }
                        }
                     }
                  } catch (RuntimeException var20) {
                  }
               }

               if (message.requestId != null && (message.messageType == MessageType.ACK || message.messageType == MessageType.ERROR)) {
                  MessageType pendingRoomOperation = this.pendingRoomOperations.get(message.requestId);
                  if (pendingRoomOperation != null) {
                     if (message.messageType == MessageType.ERROR) {
                        if (this.pendingRoomOperations.remove(message.requestId, pendingRoomOperation)) {
                           this.acknowledgedRoomOperations.remove(message.requestId);
                           this.cancelRoomOperationTimeout(message.requestId);
                           String failedHeroClass = pendingRoomHeroClassSelections.remove(message.requestId);
                           if (failedHeroClass != null && failedHeroClass.equals(requestedRoomHeroClass)) {
                              requestedRoomHeroClass = null;
                           }
                           this.roomLifecycleError = roomOperationErrorCode(message.payloadJson, pendingRoomOperation);
                           notifyRoomLobbyStateChanged();
                        }
                     } else {
                        String acknowledgementError = roomOperationAckErrorCode(message.payloadJson, pendingRoomOperation);
                        if (acknowledgementError != null) {
                           this.pendingRoomOperations.remove(message.requestId, pendingRoomOperation);
                           this.acknowledgedRoomOperations.remove(message.requestId);
                           this.cancelRoomOperationTimeout(message.requestId);
                           String failedHeroClass = pendingRoomHeroClassSelections.remove(message.requestId);
                           if (failedHeroClass != null && failedHeroClass.equals(requestedRoomHeroClass)) {
                              requestedRoomHeroClass = null;
                           }
                           this.roomLifecycleError = acknowledgementError;
                        } else if (pendingRoomOperation == MessageType.CREATE_ROOM
                                || pendingRoomOperation == MessageType.JOIN_ROOM) {
                           // Entry ACK acknowledges command acceptance only. Membership is completed by ROOM_STATE.
                           this.acknowledgedRoomOperations.put(message.requestId, true);
                           this.roomLifecycleError = null;
                        } else if (pendingRoomOperation == MessageType.HERO_SELECT) {
                           // The ACK accepts the request; authoritative ROOM_STATE confirms the roster value.
                           this.acknowledgedRoomOperations.put(message.requestId, true);
                           this.roomLifecycleError = null;
                        } else {
                           // READY, MATCH_START and LEAVE remain ACK-completed protocol operations.
                           this.pendingRoomOperations.remove(message.requestId, pendingRoomOperation);
                           this.acknowledgedRoomOperations.remove(message.requestId);
                           this.cancelRoomOperationTimeout(message.requestId);
                           this.roomLifecycleError = null;
                        }
                        notifyRoomLobbyStateChanged();
                     }
                  }
               }
               if ((message.messageType == MessageType.ACTION_ACCEPTED || message.messageType == MessageType.ACK) && message.requestId != null) {
                  this.pendingActions.remove(message.requestId);
               } else if (message.messageType == MessageType.ERROR && message.requestId != null) {
                  Long rejectedRebaseTerm = (Long)this.publisherRebaseRequests.remove(message.requestId);
                  boolean rejectedPublisherRebase = rejectedRebaseTerm != null && rejectedRebaseTerm == this.levelPublisherTerm && this.levelPublisher;
                  if (rejectedPublisherRebase) {
                     this.publisherRebaseSentTerm = -1L;
                     this.requestResync(message.sequence);
                  }

                  NetworkMessage rejected = (NetworkMessage)this.pendingActions.remove(message.requestId);
                   this.clearRejectedDeathmatchRespawn(message.requestId);
                  boolean rejectedNativeTurn = false;
                  if (rejected != null && rejected.messageType == MessageType.LEVEL_DATA && rejected.payloadJson != null) {
                     try {
                        JsonValue rejectedSnapshot = (new JsonReader()).parse(rejected.payloadJson);
                        JsonValue tick = rejectedSnapshot == null ? null : rejectedSnapshot.get("nativeWorldTick");
                        rejectedNativeTurn = tick != null && tick.asBoolean();
                     } catch (RuntimeException var19) {
                     }
                  }

                  boolean rejectedNativeWorldMutation = false;
                  boolean rejectedWorldAction = false;
                  if (rejected != null && rejected.messageType == MessageType.LEVEL_DATA && rejected.payloadJson != null) {
                     try {
                        JsonValue rejectedSnapshot = (new JsonReader()).parse(rejected.payloadJson);
                        JsonValue mutation = rejectedSnapshot == null ? null : rejectedSnapshot.get("nativeWorldMutation");
                        rejectedNativeWorldMutation = mutation != null && mutation.asBoolean();
                     } catch (RuntimeException var18) {
                     }
                  }

                  if (rejected != null && rejected.messageType == MessageType.ACTION && rejected.payloadJson != null) {
                     try {
                        JsonValue intent = (new JsonReader()).parse(rejected.payloadJson);
                        JsonValue action = intent == null ? null : intent.get("action");
                        String name = action == null ? "" : action.asString();
                        rejectedWorldAction = "MOVE".equals(name) || "UNLOCK".equals(name) || "MINE".equals(name) || "INTERACT".equals(name) || "OPEN_CHEST".equals(name) || "LVL_TRANSITION".equals(name) || "PICKUP".equals(name) || "DROP".equals(name) || "EQUIP".equals(name) || "UNEQUIP".equals(name) || "BUY".equals(name) || "BUYBACK".equals(name) || "SELL".equals(name) || "USE_ITEM".equals(name) || "THROW".equals(name) || "ALCHEMY".equals(name) || "USE_ABILITY".equals(name);
                     } catch (RuntimeException var17) {
                     }
                  }

                  boolean rejectedTransition = rejected != null && rejected.payloadJson != null && rejected.payloadJson.contains("\"action\":\"LVL_TRANSITION\"");
                  boolean transitionAlreadyPending = message.payloadJson != null && message.payloadJson.contains("TRANSITION_PENDING");
                  if (rejectedTransition && !transitionAlreadyPending) {
                     this.floorTransitionPending = false;
                  }

                  if (rejectedNativeTurn || rejectedNativeWorldMutation || rejectedWorldAction || rejectedTransition && !transitionAlreadyPending || rejected != null && rejected.payloadJson != null && (rejected.payloadJson.contains("\"action\":\"ATTACK\"") || rejected.payloadJson.contains("\"action\":\"SYNC_MOB_STATE\"") || rejected.payloadJson.contains("\"action\":\"SYNC_PLAYER_COMBAT\"") || rejected.payloadJson.contains("\"action\":\"SYNC_HERO_STATE\"") || rejected.payloadJson.contains("\"action\":\"REVIVE\""))) {
                     this.requestResync(message.sequence);
                  }
               }

               if (message.messageType == MessageType.SESSION && message.payloadJson != null) {
                  final boolean resumingExistingSession = this.reconnectHandshakePending;
                  final boolean initialHandshakePending = this.sessionToken == null;
                  this.cancelSessionHandshakeTimeout();
                  try {
                     JsonValue payload = new JsonReader().parse(message.payloadJson);
                     if (payload == null || !payload.isObject()) throw new IllegalArgumentException("INVALID_SESSION_RESPONSE");
                     JsonValue playerIdValue = payload.get("playerId");
                     JsonValue tokenValue = payload.get("sessionToken");
                     boolean validRotatedToken = tokenValue != null && !tokenValue.isNull() && tokenValue.isString()
                             && tokenValue.asString().matches("[A-Za-z0-9._~-]{16,256}");
                     boolean internetSession = this.activeTransport != null
                             && "INTERNET".equalsIgnoreCase(this.activeTransport.getTransportType());

                     if (internetSession && !resumingExistingSession
                             && (playerIdValue == null || !playerIdValue.isString()
                                 || playerIdValue.asString().isEmpty() || !validRotatedToken)) {
                        this.failInitialSession("INVALID_SESSION_RESPONSE");
                        return;
                     }
                     if (resumingExistingSession && (playerIdValue == null || playerIdValue.isNull()
                             || !this.localPlayerId.equals(playerIdValue.asString()) || !validRotatedToken)) {
                        this.endSession();
                        return;
                     }

                     if (playerIdValue != null && !playerIdValue.isNull()) this.localPlayerId = playerIdValue.asString();
                     if (tokenValue != null && !tokenValue.isNull()) this.sessionToken = tokenValue.asString();

                     JsonValue publisherValue = payload.get("isLevelPublisher");
                     JsonValue publisherIdValue = payload.get("levelPublisherId");
                     JsonValue publisherTermValue = payload.get("publisherTerm");
                     if (publisherTermValue != null && !publisherTermValue.isNull()) {
                        this.applyLevelPublisherChange(
                                publisherIdValue == null || publisherIdValue.isNull() ? null : publisherIdValue.asString(),
                                publisherTermValue.asLong());
                     } else {
                        this.levelPublisher = publisherValue != null && !publisherValue.isNull() && publisherValue.asBoolean();
                        this.levelPublisherId = this.levelPublisher ? this.localPlayerId : null;
                     }

                     JsonValue sequenceValue = payload.get("sequence");
                     if (!resumingExistingSession && sequenceValue != null && !sequenceValue.isNull()
                             && sequenceValue.isNumber() && sequenceValue.asDouble() >= 0d
                             && sequenceValue.asDouble() == Math.floor(sequenceValue.asDouble())) {
                        this.updateLastSequence(sequenceValue.asLong());
                     }
                     JsonValue seedValue = payload.get("seed");
                     if (seedValue != null && !seedValue.isNull()) {
                        this.authoritativeSeed = seedValue.asLong();
                        Dungeon.seed = this.authoritativeSeed;
                     }

                     this.initialSessionHandshakePending = false;
                      this.reconnectHandshakePending = false;
                     this.cancelSessionHandshakeTimeout();
                     this.cancelReconnectRetry();
                     this.reconnectAttemptCount = 0;
                     if (internetSession) {
                        this.isMultiplayerActive = true;
                        this.sessionError = null;
                        JsonValue lifecycleVersionValue = payload.get("roomLifecycleVersion");
                        this.roomLifecycleVersion = lifecycleVersionValue != null && lifecycleVersionValue.isNumber()
                                ? lifecycleVersionValue.asInt() : 0;
                        JsonValue membershipValue = payload.get("roomMembership");
                        this.roomMembership = membershipValue != null && membershipValue.isBoolean() && membershipValue.asBoolean();
                        JsonValue ownerValue = payload.get("roomOwnerId");
                        this.roomOwnerId = ownerValue != null && ownerValue.isString() ? ownerValue.asString() : null;
                        this.roomSequence = this.lastSequence;
                        this.roomSeed = this.authoritativeSeed == null ? 0L : this.authoritativeSeed;
                        this.sessionState = !this.roomMembership && this.roomLifecycleVersion != 0
                                ? MultiplayerManager.SessionState.SESSION_BOUND : MultiplayerManager.SessionState.ROOM_JOINED;
                        if (this.roomLifecycleVersion == 0) this.roomMembership = true;
                        else if (!resumingExistingSession && !this.roomMembership) {
                           if (this.createRoomOnConnect) this.createRoom();
                           else this.joinRoom();
                        }
                     }
                  } catch (RuntimeException malformedSession) {
                     if (resumingExistingSession) this.endSession();
                     else if (initialHandshakePending) this.failInitialSession("INVALID_SESSION_RESPONSE");
                  }
               }
               MessageRouter.routeMessage(message);
            }
         }
      }
   }

   private boolean handleLocalLanGuestAuthenticationMessage(NetworkMessage message) {
      if (localLanTransportPlayerId == null || !(activeTransport instanceof LANTransport)) return false;

      LANTransport lan = (LANTransport) activeTransport;
      if (message.messageType == MessageType.SESSION) {
         if (localLanPeerSession != null) {
            failInitialSession("LOCAL_ROOM_DUPLICATE_TRANSPORT_SESSION");
            return true;
         }
         return false;
      }

      if (message.messageType == MessageType.ROOM_AUTH_CHALLENGE) {
         boolean invitationAvailable = localLanGuestInvitationTicket != null;
         boolean resumeAvailable = localLanGuestResumeCredential != null
                 && localLanGuestResumePlayerId != null;
         if (localLanPeerSession != null || (!invitationAvailable && !resumeAvailable)) {
            failInitialSession((!invitationAvailable && !resumeAvailable)
                    ? "LOCAL_ROOM_INVITATION_REQUIRED" : "LOCAL_ROOM_UNEXPECTED_CHALLENGE");
            return true;
         }
         String expectedHostTransportId = lan.getRemoteHostId();
         if (expectedHostTransportId == null || !expectedHostTransportId.equals(message.senderId)) {
            failInitialSession("LOCAL_ROOM_HOST_ID_MISMATCH");
            return true;
         }
         try {
            LocalRoomPeerClientSession peerSession = invitationAvailable
                    ? new LocalRoomPeerClientSession(expectedHostTransportId,
                            localLanTransportPlayerId, localLanGuestInvitationTicket)
                    : new LocalRoomPeerClientSession(expectedHostTransportId,
                            localLanTransportPlayerId, localLanGuestResumePlayerId,
                            localLanGuestResumeCredential);
            if (invitationAvailable) localLanGuestInvitationTicket = null;
            NetworkMessage proof = peerSession.respondToChallenge(message);
            if (proof == null) {
               peerSession.close();
               failInitialSession("LOCAL_ROOM_CHALLENGE_INVALID");
               return true;
            }
            localLanPeerSession = peerSession;
            activeTransport.send(proof);
         } catch (RuntimeException invalidChallenge) {
            failInitialSession("LOCAL_ROOM_CHALLENGE_INVALID");
         }
         return true;
      }

      if (message.messageType == MessageType.ROOM_AUTH_ACCEPTED) {
         LocalRoomPeerClientSession peerSession = localLanPeerSession;
         if (peerSession == null || !peerSession.acceptAcceptance(message)) {
            failInitialSession("LOCAL_ROOM_ACCEPTANCE_INVALID");
            return true;
         }
         String assignedPlayerId = peerSession.getAssignedPlayerId();
         if (assignedPlayerId == null || assignedPlayerId.trim().isEmpty()) {
            failInitialSession("LOCAL_ROOM_ASSIGNED_ID_INVALID");
            return true;
         }
         localPlayerId = assignedPlayerId;
         roomAuthorityCommandPort = new AuthenticatedTransportRoomAuthorityCommandPort(
                 activeTransport, peerSession);
         roomLifecycleSession = true;
         roomLifecycleVersion = 1;
         roomMembership = false;
         roomOwnerId = null;
         roomStatus = "LOBBY";
         roomLifecycleError = null;
         sessionError = null;
         sessionState = SessionState.SESSION_BOUND;
         if (!joinRoom()) failInitialSession("LOCAL_ROOM_JOIN_REQUEST_FAILED");
         return true;
      }

      if (message.messageType == MessageType.ROOM_AUTHENTICATED_DELIVERY) {
         LocalRoomPeerClientSession peerSession = localLanPeerSession;
         NetworkMessage verifiedDelivery = peerSession == null ? null : peerSession.unwrapDelivery(message);
         if (verifiedDelivery == null) {
            failInitialSession("LOCAL_ROOM_DELIVERY_AUTHENTICATION_FAILED");
            return true;
         }
         localLanProcessingVerifiedDelivery = true;
         try {
            onMessageReceived(verifiedDelivery);
         } finally {
            localLanProcessingVerifiedDelivery = false;
         }
         return true;
      }

      // SESSION is the sole unauthenticated transport bootstrap message. Every room/game message
      // after that point must be inside an authenticated authority delivery envelope.
      failInitialSession("LOCAL_ROOM_AUTHENTICATED_MESSAGE_REQUIRED");
      return true;
   }

   private void clearLocalLanHostBootstrap() {
      LANLocalRoomAuthorityPeerListener listener = localLanHostPeerListener;
      localLanHostPeerListener = null;
      localLanHostCommandPort = null;
      localLanHostAuthority = null;
      localLanHostNativePort = null;
      localLanHostTransport = null;
      if (listener != null) {
         try { listener.close(); } catch (RuntimeException ignored) { }
      }
   }
   private void clearLocalLanGuestAuthentication() {
      if (localLanPeerSession != null) localLanPeerSession.close();
      localLanPeerSession = null;
      localLanGuestInvitationTicket = null;
      localLanTransportPlayerId = null;
   }

   private synchronized void failInitialSession(String errorCode) {
      initialSessionHandshakePending = false;
      cancelSessionHandshakeTimeout();
      cancelReconnectRetry();
      clearPendingRoomOperations();
      reconnectHandshakePending = false;
      isMultiplayerActive = false;
      sessionState = SessionState.FAILED;
      sessionError = errorCode == null || errorCode.isEmpty() ? "INITIAL_SESSION_FAILED" : errorCode;
      sessionToken = null;
      roomMembership = false;
      roomLifecycleVersion = 0;
      roomOwnerId = null;
      roomStatus = "LOBBY";
      roomLifecycleError = null;
      localRoomReady = false;
      roomSnapshotReady = false;
      roomAllReady = false;
      remotePlayers.clear();
      pendingActions.clear();
      NetworkTransport failed = activeTransport;
      activeTransport = null;
      roomAuthorityCommandPort = null;
      clearLocalLanGuestAuthentication();
      clearLocalLanHostBootstrap();
      if (failed != null) {
         try { failed.disconnect(); } catch (RuntimeException ignored) {}
      }
   }
   private boolean isRejectedSessionCredential(Throwable error) {
      if (error != null && error.getMessage() != null) {
         String message = error.getMessage();
         return message.contains("HTTP/1.1 401") || message.contains("HTTP/1.1 403") || message.contains("HTTP/1.1 409");
      } else {
         return false;
      }
   }

   public synchronized void onError(Throwable error) {
      String reason = error == null || error.getMessage() == null ? "TRANSPORT_ERROR" : error.getMessage();
      if (reconnectHandshakePending) {
         if (isRejectedSessionCredential(error)) {
            endSession();
            return;
         }
         cancelSessionHandshakeTimeout();
         reconnectHandshakePending = false;
         scheduleReconnectRetry(reason);
         return;
      }
      if (sessionToken == null) {
         failInitialSession(reason);
         return;
      }
      scheduleReconnectRetry(reason);
   }
   public static enum SessionState {
      DISCONNECTED,
      CONNECTING,
      TRANSPORT_CONNECTED,
      RECONNECTING,
      SESSION_BOUND,
      ROOM_JOINED,
      WORLD_SYNCED,
      READY,
      PLAYING,
      SUSPENDED,
      RECOVERING,
      ENDED,
      FAILED;

      // $FF: synthetic method
      private static SessionState[] $values() {
         return new SessionState[]{DISCONNECTED, CONNECTING, TRANSPORT_CONNECTED, RECONNECTING, SESSION_BOUND,
               ROOM_JOINED, WORLD_SYNCED, READY, PLAYING, SUSPENDED, RECOVERING, ENDED, FAILED};
      }
   }
}
