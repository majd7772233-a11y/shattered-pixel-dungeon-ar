package com.shatteredpixel.shatteredpixeldungeon.scenes;

import com.badlogic.gdx.Gdx;
import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothTransport;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothDeviceAccess;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothDeviceAccessRegistry;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothDeviceDiscoveryController;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothDeviceInfo;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothHostPreparationController;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.InternetTransport;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.LANTransport;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerErrorMessages;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerConnectionFlow;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerManager;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerRoomCode;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerScreenLayout;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerSceneStyle;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerTextFormatting;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.NetworkTransport;
import com.shatteredpixel.shatteredpixeldungeon.ui.ExitButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.StyledButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndError;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndOptions;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTextInput;
import com.watabou.noosa.Camera;
import com.watabou.noosa.NinePatch;
import com.watabou.noosa.Game;
import com.watabou.utils.RectF;

import java.net.SocketException;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public class MultiplayerSetupScene extends PixelScene {

    private static final Pattern IPV4_PATTERN = Pattern.compile("^([01]?\\d\\d?|2[0-4]\\d|25[0-5])\\.([01]?\\d\\d?|2[0-4]\\d|25[0-5])\\.([01]?\\d\\d?|2[0-4]\\d|25[0-5])\\.([01]?\\d\\d?|2[0-4]\\d|25[0-5])$");

    public static String selectedTransportType = "INTERNET";
    public static String roomName = generateRoomCode();
    public static String targetIp = "192.168.1.100";
    public static int targetPort = LANTransport.DEFAULT_TCP_PORT;
    public static String targetBluetoothAddress = "";
    public static String targetBluetoothName = "";
    public static boolean isHost = true;
    public static int maxPlayers = 2;

    private RenderedTextBlock hostInfoText;
    private float hostInfoY;
    private StyledButton btnEditIp;
    private StyledButton btnHostMode;
    private StyledButton btnJoinMode;
    private StyledButton btnRoomCode;
    private StyledButton btnCopyRoomCode;
    private RenderedTextBlock roomCodeDisplayText;
    private StyledButton btnBluetoothScan;
    private StyledButton btnBluetoothDevices;
    private StyledButton btnStart;
    private RenderedTextBlock bluetoothSelectionText;
    private float bluetoothSelectionY;
    private BluetoothDeviceDiscoveryController bluetoothDiscovery;
    private volatile long bluetoothUiGeneration;
    private volatile LANTransport.LANDiscoverySession lanDiscoverySession;
    private volatile long lanDiscoveryGeneration;
    private volatile boolean sceneDestroyed;
    private boolean lanHostSelected;
    private RenderedTextBlock connectionStatusText;
    private RenderedTextBlock roomModeHint;
    private NinePatch statusPanel;
    private boolean connectionPending;
    private boolean connectionTransitioned;
    private String lastConnectionStatusKey;
    private boolean compactLandscape;
    private float roomCodePanelX;
    private float roomCodePanelY;
    private float roomCodePanelWidth;
    private float roomCodePanelHeight;

    public static boolean isValidIPv4(String ip) {
        if (ip == null) return false;
        return IPV4_PATTERN.matcher(ip.trim()).matches();
    }

    @Override
    public void create() {
        super.create();
        sceneDestroyed = false;
        lanHostSelected = false;
        connectionPending = false;
        connectionTransitioned = false;
        lastConnectionStatusKey = null;
        bluetoothUiGeneration++;
        if ("BLUETOOTH".equalsIgnoreCase(selectedTransportType)) { targetBluetoothAddress = ""; targetBluetoothName = ""; }

        int w = Camera.main.width;
        int h = Camera.main.height;
        RectF commonInsets = getCommonInsets();
        compactLandscape = landscape();

        MultiplayerSceneStyle.addBackdrop(this, w, h);
        MultiplayerSceneStyle.addHeader(this, w, h, "multiplayer_title", "multiplayer_setup_intro");
        float panelWidth = compactLandscape ? Math.min(210f, w - 20f) : Math.max(1f, w - 10f);
        float panelX = (w - panelWidth) / 2f;
        float panelY = compactLandscape ? h * 0.15f : h * 0.25f;
        float panelHeight = compactLandscape ? h * 0.80f : h * 0.69f;
        MultiplayerSceneStyle.addPanel(this, Chrome.Type.WINDOW, panelX, panelY, panelWidth, panelHeight);
        roomCodePanelX = panelX + (compactLandscape ? 10f : 12f);
        roomCodePanelWidth = Math.max(1f, panelWidth - (compactLandscape ? 20f : 24f));
        roomCodePanelY = compactLandscape ? panelY + 36f : h * 0.405f;
        roomCodePanelHeight = compactLandscape ? 28f : h * 0.145f;
        if ("INTERNET".equalsIgnoreCase(selectedTransportType)) {
            MultiplayerSceneStyle.addPanel(this, Chrome.Type.WINDOW_SILVER, roomCodePanelX, roomCodePanelY,
                    roomCodePanelWidth, roomCodePanelHeight);
        }
        float statusPanelY = compactLandscape ? panelY + panelHeight - 18f : h * 0.865f;
        statusPanel = MultiplayerSceneStyle.addPanel(this, Chrome.Type.TOAST_TR, panelX + 10f, statusPanelY,
                Math.max(1f, panelWidth - 20f), 16f);
        statusPanel.visible = false;

        ExitButton backButton = new ExitButton() {
            @Override protected void onClick() {
                ShatteredPixelDungeon.switchNoFade(MultiplayerTransportScene.class);
            }
        };
        backButton.setPos(w - backButton.width() - commonInsets.right - 3, commonInsets.top + 3);
        add(backButton);

        if ("INTERNET".equalsIgnoreCase(selectedTransportType)) {
            roomName = isHost ? generateRoomCode() : "";
            float roleGap = 6f;
            float roleWidth = compactLandscape
                    ? (panelWidth - 24f - roleGap) / 2f
                    : MultiplayerScreenLayout.roleButtonWidth(w, roleGap);
            float roleLeft = compactLandscape ? panelX + 12f
                    : MultiplayerScreenLayout.roleButtonX(w, roleGap, false);
            float roleRight = compactLandscape ? panelX + panelWidth - 12f - roleWidth
                    : MultiplayerScreenLayout.roleButtonX(w, roleGap, true);
            float roleY = compactLandscape ? panelY + 7f : h * 0.30f;
            btnHostMode = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("room_role_host")) {
                @Override protected void onClick() { selectRoomRole(true); }
            };
            btnHostMode.multiline = true;
            btnHostMode.setRect(roleLeft, roleY, roleWidth, 22);
            add(btnHostMode);

            btnJoinMode = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("room_role_join")) {
                @Override protected void onClick() { selectRoomRole(false); }
            };
            btnJoinMode.multiline = true;
            btnJoinMode.setRect(roleRight, roleY, roleWidth, 22);
            add(btnJoinMode);

            roomCodeDisplayText = PixelScene.renderTextBlock("", compactLandscape ? 8 : 9);
            roomCodeDisplayText.maxWidth((int) (compactLandscape ? roomCodePanelWidth - 78f
                    : MultiplayerScreenLayout.contentWidth(w)));
            add(roomCodeDisplayText);

            btnRoomCode = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("room_code_enter")) {
                @Override protected void onClick() {
                    Game.runOnRenderThread(() -> GameScene.show(new WndTextInput(
                            Messages.get("room_code_input_title"), Messages.get("room_code_prompt"),
                            roomName, 32, false, Messages.get("join_room_action"), Messages.get("cancel")) {
                        @Override public void onSelect(boolean positive, String text) {
                            if (sceneDestroyed || !positive) return;
                            try {
                                roomName = MultiplayerRoomCode.normalize(text);
                                refreshRoomCodeLabel();
                            } catch (IllegalArgumentException invalidCode) {
                                GameScene.show(new WndError(Messages.get("room_code_invalid")));
                            }
                        }
                    }));
                }
            };
            btnRoomCode.multiline = true;
            float roomCodeButtonWidth = compactLandscape ? Math.min(142f, roomCodePanelWidth - 12f)
                    : MultiplayerScreenLayout.centeredButtonWidth(w, 190f);
            float roomCodeButtonX = compactLandscape
                    ? roomCodePanelX + (roomCodePanelWidth - roomCodeButtonWidth) / 2f
                    : MultiplayerScreenLayout.centeredX(w, roomCodeButtonWidth);
            btnRoomCode.setRect(roomCodeButtonX,
                    compactLandscape ? roomCodePanelY + 2f : h * 0.47f, roomCodeButtonWidth, 22);
            add(btnRoomCode);

            btnCopyRoomCode = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("room_code_copy")) {
                @Override protected void onClick() {
                    try {
                        Gdx.app.getClipboard().setContents(roomName);
                        setConnectionStatus("room_code_copied");
                    } catch (RuntimeException clipboardFailure) {
                        setConnectionStatus("room_code_copy_failed");
                    }
                }
            };
            btnCopyRoomCode.icon(Icons.get(Icons.COPY));
            btnCopyRoomCode.multiline = true;
            float copyButtonWidth = compactLandscape ? 66f
                    : MultiplayerScreenLayout.centeredButtonWidth(w, 150f);
            float copyButtonX = compactLandscape ? roomCodePanelX + roomCodePanelWidth - copyButtonWidth - 4f
                    : MultiplayerScreenLayout.centeredX(w, copyButtonWidth);
            float copyButtonY = compactLandscape ? roomCodePanelY + 3f : h * 0.55f;
            btnCopyRoomCode.setRect(copyButtonX, copyButtonY, copyButtonWidth, compactLandscape ? 22f : 24f);
            add(btnCopyRoomCode);
            refreshRoomCodeLabel();
            if (!compactLandscape) {
                roomModeHint = createCenteredText(Messages.get(isHost ? "room_code_share_hint"
                        : "room_code_join_hint"), 7, h * 0.64f);
            }
        }
        if ("LAN".equalsIgnoreCase(selectedTransportType)) {
            hostInfoY = compactLandscape ? panelY + 20f : h * 0.28f;
            hostInfoText = createCenteredText(Messages.get("lan_searching"), 8, hostInfoY);

            btnEditIp = new StyledButton(Chrome.Type.GREY_BUTTON_TR,
                    Messages.get("lan_ip_label") + " " + MultiplayerTextFormatting.leftToRight(targetIp)) {
                @Override
                protected void onClick() {
                    Game.runOnRenderThread(() -> {
                        GameScene.show(new WndTextInput(
                                Messages.get("lan_ip_input_title"), Messages.get("lan_ip_input_prompt"),
                                targetIp, 15, false, Messages.get("lan_connect"), Messages.get("cancel")) {
                            @Override
                            public void onSelect(boolean positive, String text) {
                                if (sceneDestroyed || !positive) return;
                                if (isValidIPv4(text)) {
                                    targetIp = text.trim();
                                    targetPort = LANTransport.DEFAULT_TCP_PORT;
                                    lanHostSelected = true;
                                    cancelLanDiscovery();
                                    isHost = false;
                                    btnEditIp.text(Messages.get("lan_ip_label") + " "
                                            + MultiplayerTextFormatting.leftToRight(targetIp));
                                } else {
                                    GameScene.show(new WndError(Messages.get("lan_ip_invalid")));
                                }
                            }
                        });
                    });
                }
            };
            btnEditIp.multiline = true;
            float ipButtonWidth = compactLandscape ? Math.min(170f, panelWidth - 24f)
                    : MultiplayerScreenLayout.centeredButtonWidth(w, 180f);
            float ipButtonX = compactLandscape ? panelX + (panelWidth - ipButtonWidth) / 2f
                    : MultiplayerScreenLayout.centeredX(w, ipButtonWidth);
            btnEditIp.setRect(ipButtonX, compactLandscape ? panelY + 43f : h * 0.46f, ipButtonWidth, 24);
            add(btnEditIp);

            try {
                final long generation = ++lanDiscoveryGeneration;
                lanDiscoverySession = LANTransport.discoverHosts(new LANTransport.LANDiscoveryCallback() {
                    @Override
                    public void onHostDiscovered(String hostName, String hostIp, int port) {
                        Game.runOnRenderThread(() -> {
                            if (sceneDestroyed || generation != lanDiscoveryGeneration || lanHostSelected) return;
                            if (!isValidIPv4(hostIp) || port < 1 || port > 65535) return;

                            lanHostSelected = true;
                            cancelLanDiscovery();
                            targetIp = hostIp;
                            targetPort = port;
                            isHost = false;
                            if (hostInfoText != null) {
                                updateCenteredText(hostInfoText, Messages.get("host_found") + ": "
                                        + MultiplayerTextFormatting.leftToRight(hostName) + " ("
                                        + MultiplayerTextFormatting.leftToRight(hostIp + ":" + port) + ")",
                                        hostInfoY);
                            }
                            if (btnEditIp != null) {
                                btnEditIp.text(Messages.get("lan_ip_label") + " "
                                        + MultiplayerTextFormatting.leftToRight(targetIp));
                            }
                        });
                    }

                    @Override
                    public void onDiscoveryFinished(boolean cancelled, int discoveredHostCount) {
                        if (cancelled || discoveredHostCount > 0) return;
                        Game.runOnRenderThread(() -> {
                            if (sceneDestroyed || generation != lanDiscoveryGeneration || lanHostSelected
                                    || hostInfoText == null) return;
                            updateCenteredText(hostInfoText, Messages.get("lan_no_hosts_found"), hostInfoY);
                        });
                    }
                });
            } catch (SocketException discoveryFailure) {
                updateCenteredText(hostInfoText, Messages.get("lan_discovery_unavailable"), hostInfoY);
            }
        } else if ("BLUETOOTH".equalsIgnoreCase(selectedTransportType)) {
            maxPlayers = BluetoothTransport.MAX_BLUETOOTH_PLAYERS;
            add(createCenteredText(Messages.get("bt_limit_error"), 7, compactLandscape ? panelY + 2f : h * 0.16f));

            hostInfoY = compactLandscape ? panelY + 20f : h * 0.28f;
            hostInfoText = createCenteredText(Messages.get(isHost ? "bt_host_visible" : "bt_search_devices"),
                    8, hostInfoY);

            if (!isHost) {
                btnBluetoothScan = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("bt_search_devices")) {
                    @Override protected void onClick() { toggleBluetoothDiscovery(); }
                };
                btnBluetoothScan.multiline = true;
                float bluetoothButtonWidth = compactLandscape ? Math.min(170f, panelWidth - 24f)
                        : MultiplayerScreenLayout.centeredButtonWidth(w, 180f);
                float bluetoothButtonX = compactLandscape ? panelX + (panelWidth - bluetoothButtonWidth) / 2f
                        : MultiplayerScreenLayout.centeredX(w, bluetoothButtonWidth);
                btnBluetoothScan.setRect(bluetoothButtonX,
                        compactLandscape ? panelY + 34f : h * 0.38f, bluetoothButtonWidth, 24);
                add(btnBluetoothScan);

                btnBluetoothDevices = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("bt_choose_device")) {
                    @Override protected void onClick() { showBluetoothDevicePicker(); }
                };
                btnBluetoothDevices.multiline = true;
                btnBluetoothDevices.setRect(bluetoothButtonX,
                        compactLandscape ? panelY + 61f : h * 0.55f, bluetoothButtonWidth, 24);
                btnBluetoothDevices.enable(false);
                add(btnBluetoothDevices);

                bluetoothSelectionY = compactLandscape ? panelY + 88f : h * 0.72f;
                bluetoothSelectionText = createCenteredText(Messages.get("bt_device_required"),
                        7, bluetoothSelectionY);
            } else {
                add(createCenteredText(Messages.get("bt_host_visibility_window"), 7,
                        compactLandscape ? panelY + 48f : h * 0.44f));
            }
        }
        btnStart = new StyledButton(Chrome.Type.GREY_BUTTON_TR,
                Messages.get("INTERNET".equalsIgnoreCase(selectedTransportType)
                        ? (isHost ? "create_room_action" : "join_room_action") : "start_game")) {
            @Override
            protected void onClick() {
                handleStartButton();
            }
        };
        btnStart.icon(Icons.get(Icons.ENTER));
        btnStart.multiline = true;
        btnStart.textColor(Window.TITLE_COLOR);
        float startButtonWidth = compactLandscape ? Math.min(170f, panelWidth - 24f)
                : MultiplayerScreenLayout.centeredButtonWidth(w, 180f);
        float startButtonX = compactLandscape ? panelX + (panelWidth - startButtonWidth) / 2f
                : MultiplayerScreenLayout.centeredX(w, startButtonWidth);
        float startButtonY = compactLandscape ? panelY + panelHeight - 42f
                : h * ("BLUETOOTH".equalsIgnoreCase(selectedTransportType) && !isHost ? 0.78f : 0.74f);
        btnStart.setRect(startButtonX, startButtonY, startButtonWidth, compactLandscape ? 22f : 24f);
        add(btnStart);

        connectionStatusText = PixelScene.renderTextBlock(7);
        connectionStatusText.maxWidth((int) (compactLandscape ? panelWidth - 34f
                : MultiplayerScreenLayout.contentWidth(w) - 12));
        connectionStatusText.hardlight(0xFFFFCC);
        connectionStatusText.visible = false;
        connectionStatusText.setPos(compactLandscape ? panelX + 17f
                : MultiplayerScreenLayout.horizontalMargin(w) + 6,
                compactLandscape ? panelY + panelHeight - 16f
                : h * ("BLUETOOTH".equalsIgnoreCase(selectedTransportType) ? 0.93f : 0.90f));
        add(connectionStatusText);
    }

    @Override
    public void update() {
        super.update();
        if (connectionPending && !sceneDestroyed && !connectionTransitioned) updateConnectionFlow();
    }

    private RenderedTextBlock createCenteredText(String value, int size, float y) {
        RenderedTextBlock text = PixelScene.renderTextBlock(value, size);
        text.maxWidth((int) MultiplayerScreenLayout.contentWidth(Camera.main.width));
        updateCenteredText(text, value, y);
        add(text);
        return text;
    }

    private void updateCenteredText(RenderedTextBlock text, String value, float y) {
        if (text == null) return;
        text.text(value);
        text.maxWidth((int) MultiplayerScreenLayout.contentWidth(Camera.main.width));
        text.setPos(MultiplayerScreenLayout.centeredX(Camera.main.width,
                Math.min(text.width(), MultiplayerScreenLayout.contentWidth(Camera.main.width))), y);
        PixelScene.align(text);
    }

    private void updateConnectionFlow() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        MultiplayerConnectionFlow.Stage stage = MultiplayerConnectionFlow.evaluate(
                manager.getSessionState(), manager.getRoomLifecycleVersion(), manager.isRoomMember(),
                manager.hasPendingRoomOperations(), manager.getSessionError(), manager.getRoomLifecycleError());

        switch (stage) {
            case CONNECTING:
                setConnectionStatus("multiplayer_connection_connecting");
                break;
            case AUTHENTICATING:
                setConnectionStatus("multiplayer_connection_authenticating");
                break;
            case OPENING_ROOM:
                setConnectionStatus(isHost ? "multiplayer_connection_creating_room" : "multiplayer_connection_joining_room");
                break;
            case WAITING_ROOM:
                setConnectionStatus("multiplayer_connection_waiting_room");
                break;
            case RETRYING:
                setConnectionStatus("multiplayer_connection_retrying");
                break;
            case ROOM_CONFIRMED:
                connectionPending = false;
                connectionTransitioned = true;
                ShatteredPixelDungeon.switchNoFade(HeroSelectScene.class);
                break;
            case UNSUPPORTED_ROOM_LIFECYCLE:
                failConnection("multiplayer_connection_unsupported_room");
                break;
            case FAILED:
            default:
                String roomError = manager.getRoomLifecycleError();
                String error = manager.getSessionError();
                String messageKey = roomError != null
                        ? MultiplayerErrorMessages.messageKey(roomError)
                        : error != null ? MultiplayerErrorMessages.messageKey(error) : "connection_start_failed";
                failConnection(messageKey);
                break;
        }
    }

    private void setConnectionStatus(String messageKey) {
        if (sceneDestroyed || connectionStatusText == null || messageKey == null
                || messageKey.equals(lastConnectionStatusKey)) return;
        lastConnectionStatusKey = messageKey;
        connectionStatusText.visible = true;
        if (statusPanel != null) statusPanel.visible = true;
        connectionStatusText.text(Messages.get(messageKey));
    }

    private void setSetupControlsEnabled(boolean enabled) {
        if (btnStart != null) btnStart.enable(enabled);
        if (btnHostMode != null) btnHostMode.enable(enabled);
        if (btnJoinMode != null) btnJoinMode.enable(enabled);
        if (btnRoomCode != null) btnRoomCode.enable(enabled && !isHost);
        if (btnCopyRoomCode != null) btnCopyRoomCode.enable(enabled && isHost);
    }

    private void failConnection(String messageKey) {
        if (!connectionPending) return;
        connectionPending = false;
        connectionTransitioned = false;
        MultiplayerManager.getInstance().endSession();
        if (isHost && ("connection_room_code_taken".equals(messageKey)
                || "connection_room_closed".equals(messageKey))) {
            roomName = generateRoomCode();
            refreshRoomCodeLabel();
            messageKey = "connection_room_code_taken";
        }
        setSetupControlsEnabled(true);
        setConnectionStatus("multiplayer_connection_failed");
        add(new WndError(Messages.get(messageKey == null ? "connection_start_failed" : messageKey)));
    }

    private static String generateRoomCode() {
        return MultiplayerRoomCode.generate();
    }

    private void selectRoomRole(boolean host) {
        if (connectionPending || isHost == host) return;
        isHost = host;
        roomName = host ? generateRoomCode() : "";
        refreshRoomCodeLabel();
        if (roomModeHint != null) updateCenteredText(roomModeHint,
                Messages.get(isHost ? "room_code_share_hint" : "room_code_join_hint"),
                Camera.main.height * 0.64f);
        setSetupControlsEnabled(true);
    }

    private void refreshRoomCodeLabel() {
        if (btnHostMode != null) btnHostMode.textColor(isHost ? Window.TITLE_COLOR : 0xAAAAAA);
        if (btnJoinMode != null) btnJoinMode.textColor(isHost ? 0xAAAAAA : Window.TITLE_COLOR);
        if (roomCodeDisplayText != null) {
            boolean hasRoomCode = roomName != null && !roomName.isEmpty();
            roomCodeDisplayText.visible = isHost;
            String value = Messages.get("room_code_display") + " "
                    + (hasRoomCode ? MultiplayerTextFormatting.leftToRight(roomName) : "");
            if (compactLandscape) {
                roomCodeDisplayText.text(value);
                roomCodeDisplayText.maxWidth(Math.max(1, (int) roomCodePanelWidth - 78));
                roomCodeDisplayText.setPos(roomCodePanelX + 6,
                        roomCodePanelY + (roomCodePanelHeight - roomCodeDisplayText.height()) / 2f);
                PixelScene.align(roomCodeDisplayText);
            } else {
                updateCenteredText(roomCodeDisplayText, value, Camera.main.height * 0.47f);
            }
        }
        if (btnRoomCode != null) {
            btnRoomCode.visible = !isHost;
            btnRoomCode.active = !isHost && !connectionPending;
            btnRoomCode.text(roomName == null || roomName.isEmpty()
                    ? Messages.get("room_code_enter")
                    : Messages.get("room_code_enter") + "  " + MultiplayerTextFormatting.leftToRight(roomName));
        }
        if (btnCopyRoomCode != null) {
            btnCopyRoomCode.visible = isHost;
            btnCopyRoomCode.enable(isHost && !connectionPending);
        }
        if (btnStart != null && "INTERNET".equalsIgnoreCase(selectedTransportType)) {
            btnStart.text(Messages.get(isHost ? "create_room_action" : "join_room_action"));
        }
    }
    private void showConnectionStartFailure(Throwable failure) {
        String messageKey = MultiplayerErrorMessages.messageKey(failure == null ? null : failure.getMessage());
        add(new WndError(Messages.get(messageKey)));
    }

    private void showUnsupportedTransport() {
        String messageKey = "BLUETOOTH".equalsIgnoreCase(selectedTransportType)
                ? "bluetooth_authority_unavailable" : "lan_authority_unavailable";
        add(new WndError(Messages.get(messageKey)));
    }
    private void cancelLanDiscovery() {
        LANTransport.LANDiscoverySession session = lanDiscoverySession;
        lanDiscoverySession = null;
        if (session != null) session.cancel();
    }

    private void handleStartButton() {
        if (connectionPending) return;
        if (!MultiplayerConnectionFlow.supportsAuthoritativeRoom(selectedTransportType)) {
            showUnsupportedTransport();
            return;
        }
        if (!"BLUETOOTH".equalsIgnoreCase(selectedTransportType)) {
            startMultiplayerSession();
            return;
        }
        if (isHost) {
            prepareBluetoothHost();
            return;
        }
        BluetoothDeviceInfo selected = bluetoothDiscovery == null ? null : bluetoothDiscovery.getSelectedDevice();
        if (selected == null) {
            showBluetoothError("BLUETOOTH_DEVICE_REQUIRED");
            return;
        }
        targetBluetoothAddress = selected.getAddress();
        targetBluetoothName = selected.displayName();
        startMultiplayerSession();
    }

    private void prepareBluetoothHost() {
        final BluetoothDeviceAccess access = BluetoothDeviceAccessRegistry.get();
        if (access == null) {
            showBluetoothError("BLUETOOTH_UNAVAILABLE");
            return;
        }
        final long attempt = ++bluetoothUiGeneration;
        if (btnStart != null) btnStart.enable(false);
        updateBluetoothStatus(Messages.get("bt_host_visible"));
        BluetoothHostPreparationController.requestVisibility(access, 300,
                new BluetoothHostPreparationController.ContinueCheck() {
                    @Override public boolean shouldContinue() {
                        return !sceneDestroyed && attempt == bluetoothUiGeneration;
                    }
                }, new BluetoothDeviceAccess.ResultCallback() {
                    @Override public void onResult(final boolean visible, final String errorCode) {
                        Game.runOnRenderThread(() -> {
                            if (sceneDestroyed || attempt != bluetoothUiGeneration) return;
                            if (btnStart != null) btnStart.enable(true);
                            if (!visible) {
                                showBluetoothError(errorCode);
                                return;
                            }
                            updateBluetoothStatus(Messages.get("bt_host_visibility_window"));
                            startMultiplayerSession();
                        });
                    }
                });
    }
    private void toggleBluetoothDiscovery() {
        if (bluetoothDiscovery != null) {
            BluetoothDeviceDiscoveryController.State state = bluetoothDiscovery.getState();
            if (state == BluetoothDeviceDiscoveryController.State.PREPARING
                    || state == BluetoothDeviceDiscoveryController.State.DISCOVERING) {
                bluetoothDiscovery.cancel();
                if (btnBluetoothScan != null) btnBluetoothScan.text(Messages.get("bt_search_devices"));
                return;
            }
        }
        startBluetoothDiscovery();
    }

    private void startBluetoothDiscovery() {
        final BluetoothDeviceAccess access = BluetoothDeviceAccessRegistry.get();
        if (access == null) {
            showBluetoothError("BLUETOOTH_UNAVAILABLE");
            return;
        }
        if (bluetoothDiscovery == null) bluetoothDiscovery = new BluetoothDeviceDiscoveryController(access);
        targetBluetoothAddress = "";
        targetBluetoothName = "";
        if (bluetoothSelectionText != null) {
            updateCenteredText(bluetoothSelectionText, Messages.get("bt_device_required"), bluetoothSelectionY);
        }
        if (btnBluetoothDevices != null) btnBluetoothDevices.enable(false);
        if (btnBluetoothScan != null) btnBluetoothScan.text(Messages.get("bt_stop_search"));
        updateBluetoothStatus(Messages.get("bt_searching"));
        final long attempt = ++bluetoothUiGeneration;
        try {
            bluetoothDiscovery.start(new BluetoothDeviceDiscoveryController.Listener() {
                @Override public void onDevicesChanged(final List<BluetoothDeviceInfo> devices) {
                    Game.runOnRenderThread(() -> {
                        if (sceneDestroyed || attempt != bluetoothUiGeneration) return;
                        if (btnBluetoothDevices != null) btnBluetoothDevices.enable(!devices.isEmpty());
                        updateBluetoothStatus(Messages.get("bt_searching") + " (" + devices.size() + ")");
                    });
                }

                @Override public void onDiscoveryFinished(final boolean cancelled, final String errorCode) {
                    Game.runOnRenderThread(() -> {
                        if (sceneDestroyed || attempt != bluetoothUiGeneration) return;
                        if (btnBluetoothScan != null) btnBluetoothScan.text(Messages.get("bt_search_devices"));
                        if (cancelled) {
                            updateBluetoothStatus(Messages.get("bt_search_devices"));
                        } else if (errorCode != null) {
                            updateBluetoothStatus(Messages.get(MultiplayerErrorMessages.messageKey(errorCode)));
                        } else if (bluetoothDiscovery.getDevices().isEmpty()) {
                            updateBluetoothStatus(Messages.get("bt_no_devices"));
                        } else {
                            updateBluetoothStatus(Messages.get("bt_devices_found") + " " + bluetoothDiscovery.getDevices().size());
                        }
                        if (btnBluetoothDevices != null) {
                            btnBluetoothDevices.enable(!bluetoothDiscovery.getDevices().isEmpty());
                        }
                    });
                }

                @Override public void onSelectedDeviceLost(final String address) {
                    Game.runOnRenderThread(() -> {
                        if (sceneDestroyed || attempt != bluetoothUiGeneration) return;
                        targetBluetoothAddress = "";
                        targetBluetoothName = "";
                        if (bluetoothSelectionText != null) {
                            updateCenteredText(bluetoothSelectionText, Messages.get("bt_device_required"),
                                    bluetoothSelectionY);
                        }
                        showBluetoothError("BLUETOOTH_DEVICE_NOT_FOUND");
                    });
                }
            });
        } catch (RuntimeException failure) {
            if (btnBluetoothScan != null) btnBluetoothScan.text(Messages.get("bt_search_devices"));
            showBluetoothError(failure.getMessage());
        }
    }

    private void showBluetoothDevicePicker() {
        showBluetoothDevicePicker(0);
    }

    private void showBluetoothDevicePicker(final int requestedPage) {
        if (bluetoothDiscovery == null) {
            showBluetoothError("BLUETOOTH_DEVICE_REQUIRED");
            return;
        }
        if (sceneDestroyed) return;
        final long pickerGeneration = bluetoothUiGeneration;
        final List<BluetoothDeviceInfo> snapshot = bluetoothDiscovery.getDevices();
        if (snapshot.isEmpty()) {
            ShatteredPixelDungeon.scene().addToFront(new WndError(Messages.get("bt_no_devices")));
            return;
        }

        final int pageSize = 6;
        final int pageCount = (snapshot.size() + pageSize - 1) / pageSize;
        final int page = Math.max(0, Math.min(pageCount - 1, requestedPage));
        final int firstDevice = page * pageSize;
        final int deviceCount = Math.min(pageSize, snapshot.size() - firstDevice);
        final boolean hasPrevious = page > 0;
        final boolean hasNext = page + 1 < pageCount;
        final int previousOption = hasPrevious ? 0 : -1;
        final int firstDeviceOption = hasPrevious ? 1 : 0;
        final int nextOption = hasNext ? firstDeviceOption + deviceCount : -1;
        final int cancelOption = firstDeviceOption + deviceCount + (hasNext ? 1 : 0);
        String[] options = new String[cancelOption + 1];

        if (hasPrevious) options[previousOption] = Messages.get("bt_previous_devices");
        for (int i = 0; i < deviceCount; i++) {
            BluetoothDeviceInfo device = snapshot.get(firstDevice + i);
            String name = device.displayName();
            if (name.length() > 16) name = name.substring(0, 13) + "...";
            String suffix = device.getAddress().substring(device.getAddress().length() - 5);
            options[firstDeviceOption + i] = name
                    + (device.isPaired() ? " " + Messages.get("bt_paired") : "")
                    + " [" + suffix + "]";
        }
        if (hasNext) options[nextOption] = Messages.get("bt_more_devices");
        options[cancelOption] = Messages.get("cancel");

        ShatteredPixelDungeon.scene().addToFront(new WndOptions(Messages.get("bt_choose_device"),
                Messages.get("bt_pairing_system_prompt"), options) {
            @Override protected void onSelect(int index) {
                if (sceneDestroyed || pickerGeneration != bluetoothUiGeneration) return;
                if (hasPrevious && index == previousOption) {
                    showBluetoothDevicePicker(page - 1);
                    return;
                }
                if (hasNext && index == nextOption) {
                    showBluetoothDevicePicker(page + 1);
                    return;
                }
                int selectedIndex = index - firstDeviceOption + firstDevice;
                if (index < firstDeviceOption || index >= firstDeviceOption + deviceCount
                        || selectedIndex < 0 || selectedIndex >= snapshot.size()
                        || bluetoothDiscovery == null) return;
                try {
                    BluetoothDeviceInfo selected = bluetoothDiscovery.select(snapshot.get(selectedIndex).getAddress());
                    targetBluetoothAddress = selected.getAddress();
                    targetBluetoothName = selected.displayName();
                    if (bluetoothDiscovery.getState() == BluetoothDeviceDiscoveryController.State.DISCOVERING) {
                        bluetoothDiscovery.cancel();
                    }
                    if (bluetoothSelectionText != null) {
                        updateCenteredText(bluetoothSelectionText, Messages.get("bt_selected") + " "
                                + MultiplayerTextFormatting.leftToRight(targetBluetoothName), bluetoothSelectionY);
                    }
                } catch (IllegalStateException disappeared) {
                    targetBluetoothAddress = "";
                    targetBluetoothName = "";
                    showBluetoothError(disappeared.getMessage());
                }
            }
        });
    }
    private void updateBluetoothStatus(String message) {
        if (hostInfoText == null || message == null) return;
        updateCenteredText(hostInfoText, message, hostInfoY);
    }

    private void showBluetoothError(String errorCode) {
        String key = MultiplayerErrorMessages.messageKey(errorCode);
        ShatteredPixelDungeon.scene().addToFront(new WndError(Messages.get(key)));
    }
    private void startMultiplayerSession() {
        if (connectionPending) return;
        if (!MultiplayerConnectionFlow.supportsAuthoritativeRoom(selectedTransportType)) {
            showUnsupportedTransport();
            return;
        }
        NetworkTransport transport = null;
        try {
            String endpoint;
            String playerId = UUID.randomUUID().toString();

            if ("LAN".equalsIgnoreCase(selectedTransportType)) {
                LANTransport lan = new LANTransport();
                transport = lan;
                if (isHost) {
                    lan.startServer(LANTransport.DEFAULT_TCP_PORT, Messages.get("lan_default_host_name"), playerId, null);
                    endpoint = LANTransport.LOCAL_HOST_ENDPOINT;
                } else {
                    if (!isValidIPv4(targetIp) || targetPort < 1 || targetPort > 65535) {
                        throw new IllegalArgumentException("LAN_ENDPOINT_INVALID");
                    }
                    endpoint = targetIp + ":" + targetPort;
                }
            } else if ("BLUETOOTH".equalsIgnoreCase(selectedTransportType)) {
                BluetoothTransport bt = new BluetoothTransport();
                transport = bt;
                if (isHost) {
                    endpoint = BluetoothTransport.SERVER_ENDPOINT;
                } else {
                    if (targetBluetoothAddress == null || targetBluetoothAddress.trim().isEmpty()) {
                        throw new IllegalStateException("BLUETOOTH_DEVICE_REQUIRED");
                    }
                    endpoint = targetBluetoothAddress;
                }
            } else {
                roomName = MultiplayerRoomCode.normalize(roomName);
                refreshRoomCodeLabel();
                transport = new InternetTransport();
                endpoint = InternetTransport.buildRoomEndpoint(roomName);
            }

            connectionPending = true;
            connectionTransitioned = false;
            lastConnectionStatusKey = null;
            setSetupControlsEnabled(false);
            setConnectionStatus("multiplayer_connection_connecting");
            MultiplayerManager.getInstance().startSession(endpoint, playerId, transport, isHost);
        } catch (Exception startupFailure) {
            if (transport instanceof LANTransport || transport instanceof BluetoothTransport) {
                try { transport.disconnect(); } catch (RuntimeException ignored) { }
            }
            connectionPending = false;
            setSetupControlsEnabled(true);
            setConnectionStatus("multiplayer_connection_failed");
            showConnectionStartFailure(startupFailure);
            return;
        }
    }

    @Override
    public void destroy() {
        sceneDestroyed = true;
        connectionPending = false;
        if (!connectionTransitioned) MultiplayerManager.getInstance().endSession();
        bluetoothUiGeneration++;
        if (bluetoothDiscovery != null) { bluetoothDiscovery.dispose(); bluetoothDiscovery = null; }
        lanDiscoveryGeneration++;
        cancelLanDiscovery();
        super.destroy();
    }
}
