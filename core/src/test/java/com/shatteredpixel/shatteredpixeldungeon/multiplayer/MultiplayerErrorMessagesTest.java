package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

public class MultiplayerErrorMessagesTest {

    @Test
    public void mapsBluetoothAdapterAndPermissionFailuresToLocalizedMessages() {
        Assert.assertEquals("bluetooth_unavailable",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_UNAVAILABLE"));
        Assert.assertEquals("bluetooth_unavailable",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_UNSUPPORTED"));
        Assert.assertEquals("bluetooth_disabled",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_DISABLED"));
        Assert.assertEquals("bluetooth_permission_required",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_PERMISSION_REQUIRED"));
        Assert.assertEquals("bluetooth_device_required",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_DEVICE_ADDRESS_INVALID"));
        Assert.assertEquals("bluetooth_connection_failed",
                MultiplayerErrorMessages.messageKey("java.net.SocketTimeoutException: BLUETOOTH_CONNECT_TIMEOUT"));
        Assert.assertEquals("bluetooth_connection_failed",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_PROVIDER_NOT_CONNECTED"));
        Assert.assertEquals("bluetooth_connection_failed",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_TRANSPORT_FAILED"));
        Assert.assertEquals("bluetooth_connection_failed",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_FRAME_INVALID_UTF8"));        Assert.assertEquals("bt_action_pending",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_ACTION_PENDING"));
        Assert.assertEquals("bt_host_visibility_failed",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_DISCOVERABILITY_REQUEST_FAILED"));
        Assert.assertEquals("bt_enable_failed",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_ENABLE_REQUEST_FAILED"));
        Assert.assertEquals("bt_location_required",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_LOCATION_REQUIRED"));
        Assert.assertEquals("bt_permission_denied",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_PERMISSION_DENIED"));
        Assert.assertEquals("bt_permission_permanent",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_PERMISSION_PERMANENTLY_DENIED"));
        Assert.assertEquals("bt_user_cancelled",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_DISCOVERABILITY_CANCELLED"));
        Assert.assertEquals("bt_user_cancelled",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_HOST_PREPARATION_CANCELLED"));
        Assert.assertEquals("bt_device_lost",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_DEVICE_NOT_FOUND"));
        Assert.assertEquals("bt_discovery_failed",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_DISCOVERY_START_FAILED"));
        Assert.assertEquals("bt_pairing_failed",
                MultiplayerErrorMessages.messageKey("BLUETOOTH_PAIRING_CANCELLED_OR_PEER_UNAVAILABLE"));
    }
    @Test
    public void mapsInvalidLanInvitationAndPeerAuthenticationFailuresToLocalizedMessages() {
        Assert.assertEquals("lan_invitation_invalid",
                MultiplayerErrorMessages.messageKey("ROOM_INVITATION_TICKET_INVALID"));
        Assert.assertEquals("lan_invitation_invalid",
                MultiplayerErrorMessages.messageKey("LOCAL_ROOM_INVITATION_REQUIRED"));
        Assert.assertEquals("lan_invitation_invalid",
                MultiplayerErrorMessages.messageKey("LOCAL_ROOM_CHALLENGE_INVALID"));
        Assert.assertEquals("lan_invitation_invalid",
                MultiplayerErrorMessages.messageKey("LOCAL_ROOM_ACCEPTANCE_INVALID"));
    }
    @Test
    public void mapsOfflineAndBackgroundStatesToLocalizedMessages() {
        Assert.assertEquals("connection_network_unavailable",
                MultiplayerErrorMessages.messageKey("NETWORK_UNAVAILABLE"));
        Assert.assertEquals("connection_background_paused",
                MultiplayerErrorMessages.messageKey("APP_BACKGROUND"));
    }

    @Test
    public void mapsHandshakeAndRoomTimeoutsToLocalizedMessages() {
        Assert.assertEquals("connection_session_timeout",
                MultiplayerErrorMessages.messageKey("SESSION_HANDSHAKE_TIMEOUT"));
        Assert.assertEquals("connection_room_timeout",
                MultiplayerErrorMessages.messageKey("ROOM_OPERATION_TIMEOUT:CREATE_ROOM"));
    }

    @Test
    public void mapsRejectedRoomsAndSessionCredentialsToLocalizedMessages() {
        Assert.assertEquals("connection_room_rejected",
                MultiplayerErrorMessages.messageKey("ROOM_OPERATION_REJECTED:JOIN_ROOM"));
        Assert.assertEquals("connection_room_closed",
                MultiplayerErrorMessages.messageKey("ROOM_CLOSED"));
        Assert.assertEquals("connection_session_rejected",
                MultiplayerErrorMessages.messageKey("WebSocket Handshake Failed: HTTP/1.1 401 Unauthorized"));
        Assert.assertEquals("connection_session_rejected",
                MultiplayerErrorMessages.messageKey("SESSION_REPLACED"));
    }

    @Test
    public void mapsAuthoritativeRoomOperationErrorsToDistinctMessages() {
        Assert.assertEquals("connection_room_not_found",
                MultiplayerErrorMessages.messageKey("ROOM_NOT_FOUND"));
        Assert.assertEquals("connection_room_full",
                MultiplayerErrorMessages.messageKey("ROOM_FULL"));
        Assert.assertEquals("connection_room_not_joinable",
                MultiplayerErrorMessages.messageKey("ROOM_NOT_JOINABLE"));
        Assert.assertEquals("connection_room_not_joinable",
                MultiplayerErrorMessages.messageKey("MATCH_ALREADY_STARTED"));
        Assert.assertEquals("connection_room_code_taken",
                MultiplayerErrorMessages.messageKey("ROOM_ALREADY_EXISTS"));
        Assert.assertEquals("connection_invalid_room",
                MultiplayerErrorMessages.messageKey("INVALID_ROOM_CODE"));
    }

    @Test
    public void preservesServerSuppliedRoomOperationErrorCodes() {
        String quote = String.valueOf((char) 34);
        String notFound = "{" + quote + "error" + quote + ":" + quote + "ROOM_NOT_FOUND" + quote + "}";
        String full = "{" + quote + "error" + quote + ":" + quote + "ROOM_FULL" + quote + "}";
        String taken = "{" + quote + "error" + quote + ":" + quote + "ROOM_ALREADY_EXISTS" + quote + "}";
        String unexpected = "{" + quote + "unexpected" + quote + ":true}";
        Assert.assertEquals("ROOM_NOT_FOUND",
                MultiplayerManager.roomOperationErrorCode(notFound, MessageType.JOIN_ROOM));
        Assert.assertEquals("ROOM_FULL",
                MultiplayerManager.roomOperationErrorCode(full, MessageType.JOIN_ROOM));
        Assert.assertEquals("ROOM_ALREADY_EXISTS",
                MultiplayerManager.roomOperationErrorCode(taken, MessageType.CREATE_ROOM));
        Assert.assertEquals("ROOM_OPERATION_REJECTED:JOIN_ROOM",
                MultiplayerManager.roomOperationErrorCode(unexpected, MessageType.JOIN_ROOM));
        Assert.assertEquals("ROOM_OPERATION_REJECTED:UNKNOWN",
                MultiplayerManager.roomOperationErrorCode("not-json", null));
    }

    @Test
    public void mapsRoomStateTimeoutAndAcknowledgementFailuresToLocalizedMessages() {
        Assert.assertEquals("connection_room_timeout",
                MultiplayerErrorMessages.messageKey("ROOM_STATE_TIMEOUT:CREATE_ROOM"));
        Assert.assertEquals("connection_room_timeout",
                MultiplayerErrorMessages.messageKey("ROOM_STATE_TIMEOUT:JOIN_ROOM"));
        Assert.assertEquals("connection_room_rejected",
                MultiplayerErrorMessages.messageKey("ROOM_OPERATION_ACK_MISMATCH"));
        Assert.assertEquals("connection_room_rejected",
                MultiplayerErrorMessages.messageKey("INVALID_ROOM_OPERATION_ACK"));
    }

    @Test
    public void validatesAcceptedRoomOperationAcknowledgements() {
        String quote = String.valueOf((char) 34);
        String acceptedCreate = "{" + quote + "accepted" + quote + ":true," + quote
                + "operation" + quote + ":" + quote + "CREATE_ROOM" + quote + "}";
        String acceptedJoin = "{" + quote + "accepted" + quote + ":true," + quote
                + "operation" + quote + ":" + quote + "JOIN_ROOM" + quote + "}";
        String rejected = "{" + quote + "accepted" + quote + ":false," + quote
                + "operation" + quote + ":" + quote + "CREATE_ROOM" + quote + "}";
        String missingOperation = "{" + quote + "accepted" + quote + ":true}";
        Assert.assertNull(MultiplayerManager.roomOperationAckErrorCode(acceptedCreate, MessageType.CREATE_ROOM));
        Assert.assertNull(MultiplayerManager.roomOperationAckErrorCode(acceptedJoin, MessageType.JOIN_ROOM));
        Assert.assertEquals("ROOM_OPERATION_ACK_MISMATCH",
                MultiplayerManager.roomOperationAckErrorCode(acceptedJoin, MessageType.CREATE_ROOM));
        Assert.assertEquals("INVALID_ROOM_OPERATION_ACK",
                MultiplayerManager.roomOperationAckErrorCode(rejected, MessageType.CREATE_ROOM));
        Assert.assertEquals("INVALID_ROOM_OPERATION_ACK",
                MultiplayerManager.roomOperationAckErrorCode(missingOperation, MessageType.CREATE_ROOM));
        Assert.assertEquals("INVALID_ROOM_OPERATION_ACK",
                MultiplayerManager.roomOperationAckErrorCode("not-json", MessageType.CREATE_ROOM));
    }
    @Test
    public void mapsUnavailableServerAndUnknownErrorsSafely() {
        Assert.assertEquals("connection_server_unavailable",
                MultiplayerErrorMessages.messageKey("java.net.SocketTimeoutException: connect timed out"));
        Assert.assertEquals("connection_server_unavailable",
                MultiplayerErrorMessages.messageKey("java.net.UnknownHostException: host"));
        Assert.assertEquals("connection_start_failed",
                MultiplayerErrorMessages.messageKey("internal transport detail"));
        Assert.assertEquals("connection_start_failed", MultiplayerErrorMessages.messageKey(null));
        Assert.assertEquals("connection_start_failed", MultiplayerErrorMessages.messageKey(" "));
    }
}