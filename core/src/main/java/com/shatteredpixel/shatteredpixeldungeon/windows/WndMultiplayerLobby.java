package com.shatteredpixel.shatteredpixeldungeon.windows;

import com.badlogic.gdx.Gdx;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerManager;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.LANTransport;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.LanRoomInvitation;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.GameMode;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerLobbyBackAction;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerErrorMessages;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.RoomMemberInfo;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.RoomLobbyState;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.RoomLobbyPresentation;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerTextFormatting;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.MultiplayerSetupScene;
import com.watabou.noosa.Game;

/** Modal room lobby. The room remains modal until the server authorizes PLAYING. */
public class WndMultiplayerLobby extends WndOptions {

    private static WndMultiplayerLobby current;
    private static boolean leaveRequested;
    private static boolean backRequested;

    private final long stateRevision;

    private WndMultiplayerLobby() {
        super(Messages.get("multiplayer_lobby_title"), buildMessage(), buildOptions());
        stateRevision = manager().getRoomStateRevision();
    }

    private static boolean isOwner(MultiplayerManager manager) {
        return manager.getLocalPlayerId() != null && manager.getLocalPlayerId().equals(manager.getRoomOwnerId());
    }

    private static MultiplayerManager manager() {
        return MultiplayerManager.getInstance();
    }

    private static boolean hasError() {
        return manager().getRoomLifecycleError() != null || manager().getSessionError() != null
                || RoomLobbyState.getError() != null;
    }

    private static String gameModeTitleKey(GameMode mode) {
        if (mode == null) return "mode_coop_title";
        switch (mode.getModeName()) {
            case "PVP_ARENA": return "mode_pvp_title";
            case "DEATHMATCH": return "mode_deathmatch_title";
            case "SURVIVAL": return "mode_survival_title";
            default: return "mode_coop_title";
        }
    }

    private static String[] buildOptions() {
        MultiplayerManager manager = manager();
        if (manager.getSessionState() == MultiplayerManager.SessionState.FAILED) {
            return new String[]{Messages.get("multiplayer_lobby_leave")};
        }
        if (manager.getSessionState() == MultiplayerManager.SessionState.RECONNECTING) {
            return new String[]{Messages.get("multiplayer_lobby_reconnecting")};
        }
        if (manager.hasPendingRoomOperations()) {
            return new String[]{Messages.get("multiplayer_lobby_connecting")};
        }
        if (!manager.isRoomMember()) {
            return hasError()
                    ? new String[]{Messages.get("multiplayer_lobby_back")}
                    : new String[]{Messages.get("multiplayer_lobby_connecting")};
        }
        if (manager.isLocalLanSession()) {
            if (isOwner(manager)) {
                return new String[]{Messages.get("multiplayer_lobby_copy_lan_invite"),
                        Messages.get("lan_lobby_start_disabled"), Messages.get("multiplayer_lobby_leave")};
            }
            return new String[]{Messages.get("multiplayer_lobby_leave")};
        }
        String ready = manager.isLocalRoomReady()
                ? Messages.get("multiplayer_lobby_unready")
                : Messages.get("multiplayer_lobby_ready");
        if (isOwner(manager)) {
            return new String[]{ready, Messages.get("multiplayer_lobby_start"),
                    Messages.get("multiplayer_lobby_cancel"), Messages.get("multiplayer_lobby_leave")};
        }
        return new String[]{ready, Messages.get("multiplayer_lobby_leave")};
    }

    private static void copyLocalLanInvitation(MultiplayerManager manager) {
        try {
            java.util.List<String> addresses = LANTransport.getLocalHostAddresses();
            if (addresses.isEmpty()) {
                GameScene.show(new WndError(Messages.get("lan_invitation_addresses_missing")));
                return;
            }
            String ticket = manager.createLocalLanHostInvitationTicket();
            String invitation = LanRoomInvitation.create(addresses, LANTransport.DEFAULT_TCP_PORT, ticket);
            Gdx.app.getClipboard().setContents(invitation);
            GameScene.show(new WndMessage(Messages.get("lan_invitation_copied")));
        } catch (RuntimeException failure) {
            GameScene.show(new WndError(Messages.get("lan_invitation_copy_failed")));
        }
    }
    private static String buildMessage() {
        MultiplayerManager manager = manager();
        StringBuilder body = new StringBuilder(384);
        String roomCode = manager.isLocalLanSession() ? Messages.get("lan_mode") : MultiplayerSetupScene.roomName;
        body.append(Messages.get("room_name")).append(' ')
                .append(MultiplayerTextFormatting.leftToRight(roomCode == null ? "" : roomCode))
                .append('\n');
        body.append(Messages.get("multiplayer_lobby_mode")).append(' ');
        if (manager.isRoomMember()) body.append(Messages.get(gameModeTitleKey(manager.getGameMode())));
        else body.append(Messages.get("multiplayer_lobby_mode_waiting"));
        body.append('\n');
        body.append(Messages.get("multiplayer_lobby_room_status")).append(' ')
                .append(Messages.get(RoomLobbyPresentation.roomStatusMessageKey(
                        manager.isRoomMember() ? manager.getRoomStatus() : null)));
        if (manager.isLocalLanSession()) {
            body.append((char) 10).append(Messages.get("lan_lobby_gameplay_pending"));
        }
        if (manager.getSessionState() == MultiplayerManager.SessionState.RECONNECTING) {
            body.append('\n').append(Messages.get("multiplayer_lobby_reconnecting"));
        }
        if (!manager.isRoomMember()) {
            body.append('\n').append(Messages.get("multiplayer_lobby_waiting_for_membership"));
        } else {
            body.append('\n').append(Messages.get("multiplayer_lobby_players")).append(' ')
                    .append(manager.getRoomMemberCount()).append('/')
                    .append(manager.getRoomMaxPlayers());
            RoomMemberInfo[] members = RoomLobbyState.getMembers();
            int readyCount = 0;
            for (RoomMemberInfo member : members) {
                if (member.isConnected() && member.isReady()) readyCount++;
            }
            if (!manager.isLocalLanSession()) {
                body.append('\n').append(Messages.get("multiplayer_lobby_ready_count"))
                        .append(' ').append(readyCount).append('/').append(members.length);
            }
            if (isOwner(manager)) body.append(" - ").append(Messages.get("multiplayer_lobby_host"));
            for (RoomMemberInfo member : members) {
                body.append('\n');
                if (member.getPlayerId().equals(manager.getLocalPlayerId())) body.append(Messages.get("multiplayer_lobby_you"));
                else {
                    String id = member.getPlayerId();
                    body.append(id.length() > 8 ? id.substring(0, 8) : id);
                }
                if (member.getPlayerId().equals(manager.getRoomOwnerId())) {
                    body.append(" ( ").append(Messages.get("multiplayer_lobby_host")).append(" )");
                }
                body.append(" - ").append(member.getClassName()).append(" - ")
                        .append(Messages.get(RoomLobbyPresentation.playerStateMessageKey(member.getState())))
                        .append(" - ");
                if (!member.isConnected()) body.append(Messages.get("multiplayer_lobby_offline"));
                else if (member.isReady()) body.append(Messages.get("multiplayer_lobby_ready"));
                else body.append(Messages.get("multiplayer_lobby_not_ready"));
            }
            if (!manager.isLocalLanSession()) {
                if (!manager.isRoomSnapshotReady()) body.append('\n').append(Messages.get("multiplayer_lobby_waiting_sync"));
                if (!manager.areAllRoomMembersReady()) body.append('\n').append(Messages.get("multiplayer_lobby_waiting_players"));
            }
        }
        String error = manager.getRoomLifecycleError() != null ? manager.getRoomLifecycleError()
                : manager.getSessionError() != null ? manager.getSessionError() : RoomLobbyState.getError();
        if (error != null) {
            body.append('\n').append(Messages.get("multiplayer_lobby_error")).append(": ")
                    .append(Messages.get(MultiplayerErrorMessages.messageKey(error)));
        }
        return body.toString();
    }

    @Override
    protected boolean enabled(int index) {
        MultiplayerManager manager = manager();
        if (manager.getSessionState() == MultiplayerManager.SessionState.RECONNECTING) return false;
        if (manager.getSessionState() == MultiplayerManager.SessionState.FAILED) return index == 0;
        if (manager.hasPendingRoomOperations()) return false;
        if (!manager.isRoomMember()) return index == 0 && hasError();
        if (hasError()) {
            if (manager.isLocalLanSession()) return isOwner(manager) ? index == 2 : index == 0;
            return isOwner(manager) ? index == 3 : index == 1;
        }
        if (manager.isLocalLanSession()) {
            return isOwner(manager) ? index == 0 || index == 2 : index == 0;
        }

        boolean synchronizedWorld = manager.isRoomSnapshotReady()
                && (manager.getSessionState() == MultiplayerManager.SessionState.WORLD_SYNCED
                    || manager.getSessionState() == MultiplayerManager.SessionState.READY);
        if (index == 0) return synchronizedWorld;
        if (isOwner(manager)) {
            if (index == 1) {
                return "LOBBY".equals(manager.getRoomStatus())
                        && manager.isLocalRoomReady() && manager.areAllRoomMembersReady()
                        && manager.isRoomSnapshotReady()
                        && manager.getSessionState() == MultiplayerManager.SessionState.READY;
            }
            if (index == 2) return RoomLobbyPresentation.ownerCanCancel(manager.getRoomStatus());
            return index == 3;
        }
        return index == 1;
    }

    @Override
    protected void onSelect(int index) {
        MultiplayerManager manager = manager();
        if (manager.getSessionState() == MultiplayerManager.SessionState.FAILED) {
            backRequested = true;
            return;
        }
        if (manager.getSessionState() == MultiplayerManager.SessionState.RECONNECTING) return;
        if (!manager.isRoomMember()) {
            if (index == 0 && hasError() && !manager.hasPendingRoomOperations()) backRequested = true;
            return;
        }
        if (manager.hasPendingRoomOperations()) return;
        if (manager.isLocalLanSession()) {
            if (isOwner(manager) && index == 0) copyLocalLanInvitation(manager);
            else if (isOwner(manager) ? index == 2 : index == 0) {
                leaveRequested = manager.leaveRoom();
            }
            return;
        }
        if (index == 0) {
            manager.setRoomReady(!manager.isLocalRoomReady());
        } else if (isOwner(manager)) {
            if (index == 1) manager.requestRoomMatchStart();
            else if (index == 2) manager.cancelRoomMatchStart();
            else if (index == 3) leaveRequested = manager.leaveRoom();
        } else if (index == 1) {
            leaveRequested = manager.leaveRoom();
        }
    }

    @Override
    public void onBackPressed() {
        MultiplayerManager manager = manager();
        MultiplayerLobbyBackAction.Action action = MultiplayerLobbyBackAction.evaluate(
                manager.isRoomMember(), manager.hasPendingRoomOperations(),
                manager.isMultiplayerActive() || manager.isRoomLifecycleRequired(),
                manager.isActiveTransportConnected(), hasError());
        if (action == MultiplayerLobbyBackAction.Action.REQUEST_LEAVE) {
            leaveRequested = manager.leaveRoom();
        } else if (action == MultiplayerLobbyBackAction.Action.CANCEL_AND_RETURN) {
            // Teardown sends LEAVE for confirmed/pending entry before invalidating stale callbacks.
            manager.endSession();
            leaveRequested = false;
            backRequested = false;
            if (current == this) current = null;
            hide();
            Game.switchScene(MultiplayerSetupScene.class);
        }
    }

    @Override
    public void destroy() {
        super.destroy();
        if (current == this) current = null;
    }

    public static void tick() {
        MultiplayerManager manager = manager();
        if (!manager.isRoomLifecycleRequired()) {
            if (current != null) current.hide();
            current = null;
            leaveRequested = false;
            backRequested = false;
            return;
        }

        if (manager.getSessionState() == MultiplayerManager.SessionState.ENDED
                && manager.getGameMode() != null
                && "SURVIVAL".equals(manager.getGameMode().getModeName())) {
            if (current != null) current.hide();
            current = null;
            leaveRequested = false;
            backRequested = false;
            return;
        }

        if (manager.getSessionState() == MultiplayerManager.SessionState.PLAYING) {
            if (current != null) current.hide();
            current = null;
            leaveRequested = false;
            backRequested = false;
            return;
        }

        if ((backRequested && manager.getSessionState() == MultiplayerManager.SessionState.FAILED)
                || ((leaveRequested || backRequested) && !manager.isRoomMember()
                    && !manager.hasPendingRoomOperations())) {
            leaveRequested = false;
            backRequested = false;
            manager.endSession();
            Game.switchScene(MultiplayerSetupScene.class);
            return;
        }
        if (leaveRequested && manager.isRoomMember() && !manager.hasPendingRoomOperations() && hasError()) {
            leaveRequested = false;
        }

        if (current != null && current.stateRevision != RoomLobbyState.getRevision()) {
            current.hide();
        }
        if (current == null && !GameScene.showingWindow()) {
            current = new WndMultiplayerLobby();
            GameScene.show(current);
        }
    }
}