package com.shatteredpixel.shatteredpixeldungeon.scenes;

import com.badlogic.gdx.Gdx;
import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothTransport;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.GameMode;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.CoopMode;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.PvPMode;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.DeathmatchMode;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.SurvivalMode;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothDeviceAccess;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothDeviceAccessRegistry;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothDeviceDiscoveryController;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothDeviceInfo;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.BluetoothHostPreparationController;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.InternetTransport;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.LANTransport;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.LanRoomInvitation;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerErrorMessages;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerConnectionFlow;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerManager;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerRoomCode;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerScreenLayout;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerSceneStyle;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerTextFormatting;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.NetworkTransport;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.TransportCallback;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.NetworkMessage;
import com.shatteredpixel.shatteredpixeldungeon.ui.ExitButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.StyledButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndError;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndOptions;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTextInput;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTitledMessage;
import com.watabou.noosa.Camera;
import com.watabou.noosa.NinePatch;
import com.watabou.noosa.Game;
import com.watabou.noosa.Scene;
import com.watabou.utils.RectF;

import java.net.SocketException;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public class MultiplayerSetupScene extends PixelScene {

    private static final Pattern IPV4_PATTERN = Pattern.compile("^([01]?\\d\\d?|2[0-4]\\d|25[0-5])\\.([01]?\\d\\d?|2[0-4]\\d|25[0-5])\\.([01]?\\d\\d?|2[0-4]\\d|25[0-5])\\.([01]?\\d\\d?|2[0-4]\\d|25[0-5])$");

    public static String selectedTransportType = "INTERNET";
    public static String roomName = generateRoomCode();
    public static String targetIp = "";
    private static String lanInvitationTicket = "";
    public static int targetPort = LANTransport.DEFAULT_TCP_PORT;
    public static String targetBluetoothAddress = "";
    public static String targetBluetoothName = "";
    public static boolean isHost = true;
    public static int maxPlayers = 2;

    private static final long BLUETOOTH_HOST_START_DELAY_MS = 1200L;
    private static final long BLUETOOTH_DISCOVERY_START_DELAY_MS = 1200L;
    private static volatile long bluetoothHostRequestGeneration;
    private static volatile long pendingBluetoothHostProbeAt;
    private static volatile boolean pendingBluetoothHostProbe;
    private static volatile long bluetoothDiscoveryRequestGeneration;
    private static volatile long pendingBluetoothDiscoveryAt;
    private static volatile boolean pendingBluetoothDiscovery;

    private RenderedTextBlock hostInfoText;
    private StyledButton btnCopyLanAddress;
    private String lanHostEndpointList;
    private float hostInfoY;
    private float statusPanelX;
    private float statusPanelY;
    private float statusPanelHeight;
    private StyledButton btnEditIp;
    private StyledButton btnLanInvitation;
    private StyledButton btnHostMode;
    private StyledButton btnJoinMode;
    private StyledButton btnModeSelect;
    private RenderedTextBlock modeSummaryText;
    private StyledButton btnLanScan;
    private StyledButton btnRoomCode;
    private StyledButton btnCopyRoomCode;
    private RenderedTextBlock roomCodeDisplayText;
    private StyledButton btnBluetoothScan;
    private StyledButton btnStart;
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
    private String lastConnectionStatusText;
    private boolean compactLandscape;
    private float roomCodePanelX;
    private float roomCodePanelY;
    private float roomCodePanelWidth;
    private float roomCodePanelHeight;
    private NetworkTransport localTransportProbe;
    private volatile long localProbeGeneration;
    private boolean localProbeRunning;
    private boolean localProbeConnected;
    private boolean localProbeStopping;
    private final List<LanDiscoveredHost> discoveredLanHosts = new java.util.ArrayList<>();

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
        lastConnectionStatusText = null;
        bluetoothUiGeneration++;
        if ("BLUETOOTH".equalsIgnoreCase(selectedTransportType)) { targetBluetoothAddress = ""; targetBluetoothName = ""; }

        int w = Camera.main.width;
        int h = Camera.main.height;
        RectF commonInsets = getCommonInsets();
        compactLandscape = landscape();

        MultiplayerSceneStyle.addBackdrop(this, w, h);
        String introKey = "INTERNET".equalsIgnoreCase(selectedTransportType)
                ? "multiplayer_setup_intro" : "LAN".equalsIgnoreCase(selectedTransportType)
                    ? "multiplayer_lan_setup_intro" : "multiplayer_local_setup_intro";
        MultiplayerSceneStyle.addHeader(this, w, h, "multiplayer_title", introKey);
        float panelWidth = compactLandscape ? Math.min(210f, w - 20f) : Math.max(1f, w - 10f);
        float panelX = (w - panelWidth) / 2f;
        float panelY = compactLandscape ? h * 0.15f : h * 0.25f;
        boolean localTransportScreen = !"INTERNET".equalsIgnoreCase(selectedTransportType);
        float panelHeight = compactLandscape ? h * 0.80f : localTransportScreen ? h * 0.70f : h * 0.69f;
        MultiplayerSceneStyle.addPanel(this, Chrome.Type.WINDOW, panelX, panelY, panelWidth, panelHeight);
        roomCodePanelX = panelX + (compactLandscape ? 10f : 12f);
        roomCodePanelWidth = Math.max(1f, panelWidth - (compactLandscape ? 20f : 24f));
        roomCodePanelY = compactLandscape ? panelY + 36f : h * 0.405f;
        roomCodePanelHeight = compactLandscape ? 28f : h * 0.145f;
        if ("INTERNET".equalsIgnoreCase(selectedTransportType)) {
            MultiplayerSceneStyle.addPanel(this, Chrome.Type.WINDOW_SILVER, roomCodePanelX, roomCodePanelY,
                    roomCodePanelWidth, roomCodePanelHeight);
        }
        statusPanelHeight = 20f;
        statusPanelX = panelX + 10f;
        statusPanelY = panelY + panelHeight - statusPanelHeight - 3f;
        statusPanel = MultiplayerSceneStyle.addPanel(this, Chrome.Type.TOAST_TR, statusPanelX, statusPanelY,
                Math.max(1f, panelWidth - 20f), statusPanelHeight);
        statusPanel.visible = false;

        ExitButton backButton = new ExitButton() {
            @Override protected void onClick() {
                cancelPendingBluetoothSetupOperations();
                ShatteredPixelDungeon.switchNoFade(MultiplayerTransportScene.class);
            }
        };
        backButton.setPos(w - backButton.width() - commonInsets.right - 3, commonInsets.top + 3);
        add(backButton);

        if ("LAN".equalsIgnoreCase(selectedTransportType)
                || "BLUETOOTH".equalsIgnoreCase(selectedTransportType)) {
            addLocalTransportRoleButtons(w, panelX, panelY, panelWidth);
        }

        if ("INTERNET".equalsIgnoreCase(selectedTransportType)) {
            maxPlayers = MultiplayerManager.getInstance().getGameMode().getMaxPlayers();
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
                    if (sceneDestroyed || connectionPending) return;
                    addToFront(new WndTextInput(
                            Messages.get("room_code_input_title"), Messages.get("room_code_prompt"),
                            roomName, 32, false, Messages.get("join_room_action"), Messages.get("cancel")) {
                        @Override protected boolean onSelectAndShouldClose(boolean positive, String text) {
                            if (!positive || sceneDestroyed) return true;
                            try {
                                roomName = MultiplayerRoomCode.normalize(text);
                                refreshRoomCodeLabel();
                                startMultiplayerSession();
                                return true;
                            } catch (IllegalArgumentException invalidCode) {
                                addToFront(new WndError(Messages.get("room_code_invalid")));
                                return false;
                            }
                        }
                    });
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
                        : "room_code_join_hint"), 7, h * 0.615f);
            }
            addGameModeControls(w, h, panelX, panelY, panelWidth);
        }
        if ("LAN".equalsIgnoreCase(selectedTransportType)) {
            maxPlayers = 4;
            hostInfoY = compactLandscape ? panelY + 34f : panelY + 36f;
            String lanInstructions = Messages.get(isHost ? "lan_host_instructions" : "lan_join_instructions");
            hostInfoText = createCenteredText(lanInstructions, 6, hostInfoY);
            if (isHost) {
                List<String> localAddresses = LANTransport.getLocalHostAddresses();
                if (!localAddresses.isEmpty()) {
                    StringBuilder endpointCopy = new StringBuilder();
                    for (String address : localAddresses) {
                        if (endpointCopy.length() > 0) endpointCopy.append("  /  ");
                        endpointCopy.append(address).append(':').append(LANTransport.DEFAULT_TCP_PORT);
                    }
                    lanHostEndpointList = endpointCopy.toString();
                    createCenteredText(Messages.get("lan_host_addresses") + " "
                            + MultiplayerTextFormatting.leftToRight(lanHostEndpointList), 5, hostInfoY + 11f);
                    btnCopyLanAddress = new StyledButton(Chrome.Type.GREY_BUTTON_TR,
                            Messages.get("lan_copy_short")) {
                        @Override protected void onClick() {
                            try {
                                Gdx.app.getClipboard().setContents(lanHostEndpointList.replace("  /  ", "\n"));
                                setConnectionStatus("lan_addresses_copied");
                            } catch (RuntimeException clipboardFailure) {
                                setConnectionStatus("lan_addresses_copy_failed");
                            }
                        }
                    };
                    btnCopyLanAddress.icon(Icons.get(Icons.COPY));
                    btnCopyLanAddress.multiline = true;
                    add(btnCopyLanAddress);
                } else {
                    updateCenteredText(hostInfoText, lanInstructions + "\n" + Messages.get("lan_host_address_unavailable"),
                            hostInfoY);
                }
            }
            if (!isHost) {
                btnEditIp = new StyledButton(Chrome.Type.GREY_BUTTON_TR,
                        lanJoinAddressLabel()) {
                    @Override protected void onClick() {
                        GameScene.show(new WndTextInput(Messages.get("lan_ip_input_title"),
                                Messages.get("lan_ip_input_prompt"), targetIp, 15, false,
                                Messages.get("lan_connect"), Messages.get("cancel")) {
                            @Override public void onSelect(boolean positive, String text) {
                                if (sceneDestroyed || !positive) return;
                                if (!isValidIPv4(text)) {
                                    GameScene.show(new WndError(Messages.get("lan_ip_invalid")));
                                    return;
                                }
                                targetIp = text.trim();
                                targetPort = LANTransport.DEFAULT_TCP_PORT;
                                lanHostSelected = true;
                                cancelLanDiscovery();
                                if (btnLanScan != null) btnLanScan.text(Messages.get("lan_scan_hosts"));
                                btnEditIp.text(lanJoinAddressLabel());
                                updateStartButtonState();
                                updateLanStatus(Messages.get("lan_manual_host_selected"));
                            }
                        });
                    }
                };
                btnEditIp.multiline = true;
                btnLanScan = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("lan_scan_hosts")) {
                    @Override protected void onClick() { toggleLanDiscovery(); }
                };
                btnLanScan.multiline = true;
                float gap = 4f;
                float controlWidth = Math.max(1f, (panelWidth - 28f - gap) / 2f);
                float controlLeft = panelX + 12f;
                float controlRight = controlLeft + controlWidth + gap;
                float controlY = compactLandscape ? panelY + 47f : panelY + 66f;
                float controlHeight = compactLandscape ? 16f : 20f;
                btnEditIp.setRect(controlLeft, controlY, controlWidth, controlHeight);
                btnLanScan.setRect(controlRight, controlY, controlWidth, controlHeight);
                add(btnEditIp);
                add(btnLanScan);

                btnLanInvitation = new StyledButton(Chrome.Type.GREY_BUTTON_TR,
                        Messages.get("lan_invitation_enter")) {
                    @Override protected void onClick() { openLanInvitationInput(); }
                };
                btnLanInvitation.multiline = true;
                float invitationY = controlY + controlHeight + (compactLandscape ? 2f : 3f);
                float invitationHeight = compactLandscape ? 14f : 18f;
                btnLanInvitation.setRect(controlLeft, invitationY, panelWidth - 24f, invitationHeight);
                add(btnLanInvitation);
                refreshLanInvitationButton();
                startLanDiscovery();
            } else {
                // Host instructions and the active endpoint are shown above.
            }
        } else if ("BLUETOOTH".equalsIgnoreCase(selectedTransportType)) {
            maxPlayers = BluetoothTransport.MAX_BLUETOOTH_PLAYERS;
            hostInfoY = compactLandscape ? panelY + 34f : panelY + 36f;
            hostInfoText = createCenteredText(Messages.get(isHost
                    ? "bt_host_instructions" : "bt_join_instructions"), 6, hostInfoY);

            if (!isHost) {
                btnBluetoothScan = new StyledButton(Chrome.Type.GREY_BUTTON_TR,
                        Messages.get("bt_search_devices")) {
                    @Override protected void onClick() { toggleBluetoothDiscovery(); }
                };
                btnBluetoothScan.multiline = true;
                float bluetoothButtonWidth = compactLandscape ? Math.min(170f, panelWidth - 24f)
                        : MultiplayerScreenLayout.centeredButtonWidth(w, 180f);
                float bluetoothButtonX = compactLandscape ? panelX + (panelWidth - bluetoothButtonWidth) / 2f
                        : MultiplayerScreenLayout.centeredX(w, bluetoothButtonWidth);
                float browseY = compactLandscape ? panelY + 48f : panelY + 66f;
                float browseHeight = compactLandscape ? 16f : 24f;
                btnBluetoothScan.setRect(bluetoothButtonX, browseY, bluetoothButtonWidth, browseHeight);
                add(btnBluetoothScan);
                updateBluetoothBrowseButton();
            }
        }
        String startLabelKey = "INTERNET".equalsIgnoreCase(selectedTransportType)
                || "LAN".equalsIgnoreCase(selectedTransportType)
                ? (isHost ? "create_room_action" : "join_room_action")
                : (isHost ? "bluetooth_test_host" : "bluetooth_test_connect");
        btnStart = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get(startLabelKey)) {
            @Override
            protected void onClick() {
                handleStartButton();
            }
        };
        btnStart.icon("INTERNET".equalsIgnoreCase(selectedTransportType)
                ? Icons.get(Icons.ENTER) : MultiplayerSceneStyle.transportIcon(selectedTransportType));
        btnStart.multiline = true;
        btnStart.textColor(Window.TITLE_COLOR);
        boolean lanHostCopyRow = "LAN".equalsIgnoreCase(selectedTransportType)
                && isHost && btnCopyLanAddress != null;
        float copyActionWidth = lanHostCopyRow ? Math.min(64f, Math.max(40f, panelWidth * 0.30f)) : 0f;
        float startButtonWidth = lanHostCopyRow
                ? Math.max(1f, panelWidth - 24f - copyActionWidth - 4f)
                : compactLandscape ? Math.min(170f, panelWidth - 24f)
                : MultiplayerScreenLayout.centeredButtonWidth(w, 180f);
        float startButtonX = lanHostCopyRow
                ? panelX + 12f + copyActionWidth + 4f
                : compactLandscape ? panelX + (panelWidth - startButtonWidth) / 2f
                : MultiplayerScreenLayout.centeredX(w, startButtonWidth);
        float startButtonY = compactLandscape || localTransportScreen ? panelY + panelHeight - 50f
                : h * 0.82f;
        float startButtonHeight = compactLandscape ? 22f : 24f;
        if (lanHostCopyRow) {
            btnCopyLanAddress.setRect(panelX + 12f, startButtonY, copyActionWidth, startButtonHeight);
        }
        btnStart.setRect(startButtonX, startButtonY, startButtonWidth, startButtonHeight);
        add(btnStart);
        updateStartButtonState();

        connectionStatusText = PixelScene.renderTextBlock(7);
        connectionStatusText.maxWidth((int) (compactLandscape ? panelWidth - 34f
                : MultiplayerScreenLayout.contentWidth(w) - 12));
        connectionStatusText.hardlight(0xFFFFCC);
        connectionStatusText.visible = false;
        connectionStatusText.setPos(statusPanelX + 7f, statusPanelY + 4f);
        add(connectionStatusText);
    }

    @Override
    public void update() {
        super.update();
        if (connectionPending && !sceneDestroyed && !connectionTransitioned) updateConnectionFlow();
        if (!sceneDestroyed && Game.scene() == this && pendingBluetoothHostProbe
                && "BLUETOOTH".equalsIgnoreCase(selectedTransportType) && isHost) {
            if (btnStart != null && !localProbeRunning) {
                btnStart.enable(false);
                btnStart.text(Messages.get("bluetooth_host_preparing"));
            }
            if (System.currentTimeMillis() >= pendingBluetoothHostProbeAt) {
                pendingBluetoothHostProbe = false;
                pendingBluetoothHostProbeAt = 0L;
                startLocalTransportProbe();
            }
        }
        if (!sceneDestroyed && Game.scene() == this && pendingBluetoothDiscovery
                && "BLUETOOTH".equalsIgnoreCase(selectedTransportType) && !isHost) {
            if (btnBluetoothScan != null) {
                btnBluetoothScan.enable(true);
                btnBluetoothScan.text(Messages.get("bt_stop_search"));
            }
            if (System.currentTimeMillis() >= pendingBluetoothDiscoveryAt) {
                pendingBluetoothDiscovery = false;
                pendingBluetoothDiscoveryAt = 0L;
                startBluetoothDiscoveryNow();
            }
        }
        if (!sceneDestroyed && localProbeRunning && localTransportProbe instanceof LANTransport && isHost
                && !localProbeConnected && !((LANTransport) localTransportProbe).getConnectedPlayerIds().isEmpty()) {
            localProbeConnected = true;
            setConnectionStatus("lan_peer_connected");
        }
    }

    private void addLocalTransportRoleButtons(int width, float panelX, float panelY, float panelWidth) {
        float gap = 6f;
        float buttonWidth = Math.max(1f, (panelWidth - 24f - gap) / 2f);
        float left = panelX + 12f;
        float right = left + buttonWidth + gap;
        float y = panelY + 7f;
        btnHostMode = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("room_role_host")) {
            @Override protected void onClick() { selectLocalTransportRole(true); }
        };
        btnHostMode.multiline = true;
        btnHostMode.setRect(left, y, buttonWidth, 22f);
        add(btnHostMode);
        btnJoinMode = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("room_role_join")) {
            @Override protected void onClick() { selectLocalTransportRole(false); }
        };
        btnJoinMode.multiline = true;
        btnJoinMode.setRect(right, y, buttonWidth, 22f);
        add(btnJoinMode);
        updateLocalRoleButtonState();
    }

    private void updateLocalRoleButtonState() {
        if (btnHostMode != null) btnHostMode.textColor(isHost ? Window.TITLE_COLOR : 0xAAAAAA);
        if (btnJoinMode != null) btnJoinMode.textColor(isHost ? 0xAAAAAA : Window.TITLE_COLOR);
    }

    private void selectLocalTransportRole(boolean host) {
        if (connectionPending || localProbeRunning || isHost == host) return;
        cancelPendingBluetoothSetupOperations();
        isHost = host;
        lanHostSelected = false;
        lanInvitationTicket = "";
        targetBluetoothAddress = "";
        targetBluetoothName = "";
        cancelLanDiscovery();
        if (bluetoothDiscovery != null) {
            bluetoothDiscovery.dispose();
            bluetoothDiscovery = null;
        }
        ShatteredPixelDungeon.switchNoFade(MultiplayerSetupScene.class);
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
        if (messageKey == null) return;
        setConnectionStatusText(Messages.get(messageKey));
    }

    private void setConnectionStatusText(String message) {
        if (sceneDestroyed || connectionStatusText == null || message == null
                || message.equals(lastConnectionStatusText)) return;
        lastConnectionStatusText = message;
        connectionStatusText.text(message);
        connectionStatusText.visible = true;
        if (statusPanel != null) statusPanel.visible = true;
        float textY = statusPanelY + Math.max(2f,
                (statusPanelHeight - connectionStatusText.height()) / 2f);
        connectionStatusText.setPos(statusPanelX + 7f, textY);
        PixelScene.align(connectionStatusText);
    }

    private void setSetupControlsEnabled(boolean enabled) {
        if (btnHostMode != null) btnHostMode.enable(enabled);
        if (btnJoinMode != null) btnJoinMode.enable(enabled);
        if (btnModeSelect != null) btnModeSelect.enable(enabled);
        if (btnRoomCode != null) btnRoomCode.enable(enabled && !isHost);
        if (btnCopyRoomCode != null) btnCopyRoomCode.enable(enabled && isHost);
        if (btnEditIp != null) btnEditIp.enable(enabled);
        if (btnLanInvitation != null) btnLanInvitation.enable(enabled);
        if (btnCopyLanAddress != null) btnCopyLanAddress.enable(enabled);
        if (btnLanScan != null) btnLanScan.enable(enabled);
        if (btnBluetoothScan != null) btnBluetoothScan.enable(enabled);
        updateBluetoothBrowseButton();
        updateStartButtonState();
    }

    private boolean canStartCurrentTransport() {
        if ("INTERNET".equalsIgnoreCase(selectedTransportType)) {
            if (isHost) return true;
            try {
                MultiplayerRoomCode.normalize(roomName);
                return true;
            } catch (IllegalArgumentException invalidCode) {
                return false;
            }
        }
        if ("LAN".equalsIgnoreCase(selectedTransportType)) {
            return isHost || (lanHostSelected && isValidIPv4(targetIp)
                    && targetPort > 0 && targetPort <= 65535
                    && LanRoomInvitation.isValidTicket(lanInvitationTicket));
        }
        if ("BLUETOOTH".equalsIgnoreCase(selectedTransportType)) {
            return isHost || (targetBluetoothAddress != null
                    && targetBluetoothAddress.matches("(?i)^[0-9a-f]{2}(:[0-9a-f]{2}){5}$"));
        }
        return false;
    }

    private void updateStartButtonState() {
        if (btnStart == null) return;
        if (localProbeRunning) {
            btnStart.enable(true);
            btnStart.text(Messages.get("transport_test_disconnect"));
            return;
        }
        btnStart.enable(!connectionPending && !pendingBluetoothHostProbe
                && canStartCurrentTransport());
    }

    private String lanJoinAddressLabel() {
        if (targetIp == null || targetIp.trim().isEmpty()) {
            return Messages.get("lan_ip_enter_address");
        }
        return Messages.get("lan_ip_label") + " "
                + MultiplayerTextFormatting.leftToRight(targetIp + ":" + targetPort);
    }

    private void openLanInvitationInput() {
        if (connectionPending || sceneDestroyed) return;
        GameScene.show(new WndTextInput(Messages.get("lan_invitation_title"),
                Messages.get("lan_invitation_prompt"), "", 1024, false,
                Messages.get("lan_invitation_apply"), Messages.get("cancel")) {
            @Override
            protected boolean onSelectAndShouldClose(boolean positive, String text) {
                if (!positive || sceneDestroyed) return true;
                LanRoomInvitation.Parsed invitation = LanRoomInvitation.parse(text);
                if (invitation == null) {
                    GameScene.show(new WndError(Messages.get("lan_invitation_invalid")));
                    return false;
                }
                cancelLanDiscovery();
                if (btnLanScan != null) btnLanScan.text(Messages.get("lan_scan_hosts"));
                if (invitation.getEndpoints().size() == 1) {
                    applyLanInvitation(invitation, 0);
                } else {
                    final String[] endpoints = new String[invitation.getEndpoints().size()];
                    for (int i = 0; i < endpoints.length; i++) {
                        LanRoomInvitation.Endpoint endpoint = invitation.getEndpoints().get(i);
                        endpoints[i] = MultiplayerTextFormatting.leftToRight(
                                endpoint.getHost() + ":" + endpoint.getPort());
                    }
                    GameScene.show(new WndOptions(Messages.get("lan_invitation_choose_address_title"),
                            Messages.get("lan_invitation_choose_address_prompt"), endpoints) {
                        @Override
                        protected void onSelect(int index) {
                            applyLanInvitation(invitation, index);
                        }
                    });
                }
                return true;
            }
        });
    }

    private void applyLanInvitation(LanRoomInvitation.Parsed invitation, int endpointIndex) {
        if (sceneDestroyed || connectionPending || invitation == null
                || endpointIndex < 0 || endpointIndex >= invitation.getEndpoints().size()) return;
        cancelLanDiscovery();
        if (btnLanScan != null) btnLanScan.text(Messages.get("lan_scan_hosts"));
        LanRoomInvitation.Endpoint endpoint = invitation.getEndpoints().get(endpointIndex);
        targetIp = endpoint.getHost();
        targetPort = endpoint.getPort();
        lanInvitationTicket = invitation.getTicket();
        lanHostSelected = true;
        if (btnEditIp != null) btnEditIp.text(lanJoinAddressLabel());
        refreshLanInvitationButton();
        updateStartButtonState();
        updateLanStatus(Messages.get("lan_invitation_loaded"));
    }
    private void refreshLanInvitationButton() {
        if (btnLanInvitation != null) {
            btnLanInvitation.text(LanRoomInvitation.isValidTicket(lanInvitationTicket)
                    ? Messages.get("lan_invitation_ready") : Messages.get("lan_invitation_enter"));
            btnLanInvitation.enable(!connectionPending);
        }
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
        ShatteredPixelDungeon.switchNoFade(MultiplayerSetupScene.class);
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
        updateStartButtonState();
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
        if (localProbeRunning) {
            stopLocalTransportProbe();
            return;
        }
        if ("INTERNET".equalsIgnoreCase(selectedTransportType)) {
            startMultiplayerSession();
            return;
        }
        if ("LAN".equalsIgnoreCase(selectedTransportType)) {
            if (!isHost && (!lanHostSelected || !isValidIPv4(targetIp)
                    || targetPort < 1 || targetPort > 65535)) {
                GameScene.show(new WndError(Messages.get("lan_host_required")));
                return;
            }
            if (!isHost && !LanRoomInvitation.isValidTicket(lanInvitationTicket)) {
                GameScene.show(new WndError(Messages.get("lan_invitation_required")));
                return;
            }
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
        startLocalTransportProbe();
    }

    public static void cancelPendingBluetoothHostStart() {
        ++bluetoothHostRequestGeneration;
        pendingBluetoothHostProbe = false;
        pendingBluetoothHostProbeAt = 0L;
    }

    public static void cancelPendingBluetoothDiscovery() {
        ++bluetoothDiscoveryRequestGeneration;
        pendingBluetoothDiscovery = false;
        pendingBluetoothDiscoveryAt = 0L;
    }

    public static void cancelPendingBluetoothSetupOperations() {
        cancelPendingBluetoothHostStart();
        cancelPendingBluetoothDiscovery();
    }

    private void prepareBluetoothHost() {
        final BluetoothDeviceAccess access = BluetoothDeviceAccessRegistry.get();
        if (access == null) {
            showBluetoothError("BLUETOOTH_UNAVAILABLE");
            return;
        }
        cancelPendingBluetoothHostStart();
        final long attempt = bluetoothHostRequestGeneration;
        if (btnStart != null) btnStart.enable(false);
        updateBluetoothStatus(Messages.get("bt_host_visible"));
        BluetoothHostPreparationController.requestVisibility(access, 300,
                new BluetoothHostPreparationController.ContinueCheck() {
                    @Override public boolean shouldContinue() {
                        return attempt == bluetoothHostRequestGeneration
                                && "BLUETOOTH".equalsIgnoreCase(selectedTransportType) && isHost;
                    }
                }, new BluetoothDeviceAccess.ResultCallback() {
                    @Override public void onResult(final boolean visible, final String errorCode) {
                        Game.runOnRenderThread(() -> {
                            if (attempt != bluetoothHostRequestGeneration
                                    || !"BLUETOOTH".equalsIgnoreCase(selectedTransportType) || !isHost) return;
                            Scene activeScene = Game.scene();
                            if (!visible) {
                                pendingBluetoothHostProbe = false;
                                pendingBluetoothHostProbeAt = 0L;
                                if (activeScene instanceof MultiplayerSetupScene) {
                                    MultiplayerSetupScene active = (MultiplayerSetupScene) activeScene;
                                    active.updateStartButtonState();
                                    active.showBluetoothError(errorCode);
                                }
                                return;
                            }
                            pendingBluetoothHostProbe = true;
                            pendingBluetoothHostProbeAt = System.currentTimeMillis() + BLUETOOTH_HOST_START_DELAY_MS;
                            if (activeScene instanceof MultiplayerSetupScene) {
                                MultiplayerSetupScene active = (MultiplayerSetupScene) activeScene;
                                active.updateBluetoothStatus(Messages.get("bt_host_visibility_window"));
                                if (active.btnStart != null) {
                                    active.btnStart.enable(false);
                                    active.btnStart.text(Messages.get("bluetooth_host_preparing"));
                                }
                            }
                        });
                    }
                });
    }

    private void toggleBluetoothDiscovery() {
        if (pendingBluetoothDiscovery) {
            cancelPendingBluetoothDiscovery();
            updateBluetoothBrowseButton();
            updateBluetoothStatus(Messages.get("bt_discovery_cancelled"));
            return;
        }
        if (bluetoothDiscovery != null) {
            BluetoothDeviceDiscoveryController.State state = bluetoothDiscovery.getState();
            if (state == BluetoothDeviceDiscoveryController.State.PREPARING
                    || state == BluetoothDeviceDiscoveryController.State.DISCOVERING) {
                bluetoothDiscovery.cancel();
                updateBluetoothBrowseButton();
                updateBluetoothStatus(Messages.get("bt_discovery_cancelled"));
                return;
            }
            if (!bluetoothDiscovery.getDevices().isEmpty()) {
                showBluetoothDevicePicker();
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
        cancelPendingBluetoothDiscovery();
        if (bluetoothDiscovery != null) {
            bluetoothDiscovery.dispose();
            bluetoothDiscovery = null;
        }
        final long attempt = bluetoothDiscoveryRequestGeneration;
        targetBluetoothAddress = "";
        targetBluetoothName = "";
        updateBluetoothBrowseButton();
        updateStartButtonState();
        if (btnBluetoothScan != null) btnBluetoothScan.enable(true);
        updateBluetoothStatus(Messages.get("bt_searching"));
        try {
            access.prepare(BluetoothDeviceAccess.Mode.DISCOVERY, new BluetoothDeviceAccess.ResultCallback() {
                @Override public void onResult(final boolean success, final String errorCode) {
                    Game.runOnRenderThread(() -> {
                        if (attempt != bluetoothDiscoveryRequestGeneration
                                || !"BLUETOOTH".equalsIgnoreCase(selectedTransportType) || isHost) return;
                        Scene activeScene = Game.scene();
                        if (!success) {
                            if (activeScene instanceof MultiplayerSetupScene) {
                                MultiplayerSetupScene active = (MultiplayerSetupScene) activeScene;
                                active.updateBluetoothBrowseButton();
                                active.updateBluetoothStatus(Messages.get(MultiplayerErrorMessages.messageKey(errorCode)));
                            }
                            return;
                        }
                        pendingBluetoothDiscovery = true;
                        pendingBluetoothDiscoveryAt = System.currentTimeMillis() + BLUETOOTH_DISCOVERY_START_DELAY_MS;
                        if (activeScene instanceof MultiplayerSetupScene) {
                            MultiplayerSetupScene active = (MultiplayerSetupScene) activeScene;
                            active.updateBluetoothStatus(Messages.get("bt_searching"));
                            active.updateBluetoothBrowseButton();
                        }
                    });
                }
            });
        } catch (RuntimeException failure) {
            cancelPendingBluetoothDiscovery();
            if (btnBluetoothScan != null) btnBluetoothScan.text(Messages.get("bt_search_devices"));
            showBluetoothError(failure.getMessage());
        }
    }

    private void startBluetoothDiscoveryNow() {
        final BluetoothDeviceAccess access = BluetoothDeviceAccessRegistry.get();
        if (access == null || sceneDestroyed || isHost || !"BLUETOOTH".equalsIgnoreCase(selectedTransportType)) return;
        if (bluetoothDiscovery != null) bluetoothDiscovery.dispose();
        bluetoothDiscovery = new BluetoothDeviceDiscoveryController(access);
        targetBluetoothAddress = "";
        targetBluetoothName = "";
        updateBluetoothBrowseButton();
        updateStartButtonState();
        updateBluetoothStatus(Messages.get("bt_searching"));
        final long attempt = ++bluetoothUiGeneration;
        try {
            bluetoothDiscovery.startPrepared(new BluetoothDeviceDiscoveryController.Listener() {
                @Override public void onDevicesChanged(final List<BluetoothDeviceInfo> devices) {
                    Game.runOnRenderThread(() -> {
                        if (sceneDestroyed || attempt != bluetoothUiGeneration) return;
                        updateBluetoothBrowseButton();
                        updateBluetoothStatus(Messages.get("bt_searching") + " (" + devices.size() + ")");
                    });
                }

                @Override public void onDiscoveryFinished(final boolean cancelled, final String errorCode) {
                    Game.runOnRenderThread(() -> {
                        if (sceneDestroyed || attempt != bluetoothUiGeneration) return;
                        updateBluetoothBrowseButton();
                        if (cancelled) {
                            updateBluetoothStatus(Messages.get("bt_search_devices"));
                        } else if (errorCode != null) {
                            updateBluetoothStatus(Messages.get(MultiplayerErrorMessages.messageKey(errorCode)));
                        } else if (bluetoothDiscovery.getDevices().isEmpty()) {
                            updateBluetoothStatus(Messages.get("bt_no_devices"));
                        } else {
                            updateBluetoothStatus(Messages.get("bt_devices_found") + " " + bluetoothDiscovery.getDevices().size());
                        }
                        updateBluetoothBrowseButton();
                    });
                }

                @Override public void onSelectedDeviceLost(final String address) {
                    Game.runOnRenderThread(() -> {
                        if (sceneDestroyed || attempt != bluetoothUiGeneration) return;
                        targetBluetoothAddress = "";
                        targetBluetoothName = "";
                        updateBluetoothBrowseButton();
                        updateStartButtonState();
                        showBluetoothError("BLUETOOTH_DEVICE_NOT_FOUND");
                    });
                }
            });
            updateBluetoothBrowseButton();
        } catch (RuntimeException failure) {
            updateBluetoothBrowseButton();
            showBluetoothError(failure.getMessage());
        }
    }

    private void addGameModeControls(int width, int height, float panelX, float panelY, float panelWidth) {
        float buttonWidth = compactLandscape ? Math.min(170f, panelWidth - 24f)
                : MultiplayerScreenLayout.centeredButtonWidth(width, 190f);
        float buttonX = compactLandscape ? panelX + (panelWidth - buttonWidth) / 2f
                : MultiplayerScreenLayout.centeredX(width, buttonWidth);
        if (!isHost) {
            modeSummaryText = PixelScene.renderTextBlock(Messages.get("mode_host_selects"), 6);
            modeSummaryText.hardlight(0xD7D0C0);
            modeSummaryText.maxWidth((int) (compactLandscape ? panelWidth - 24f : MultiplayerScreenLayout.contentWidth(width)));
            modeSummaryText.setPos(compactLandscape ? panelX + 12f : MultiplayerScreenLayout.horizontalMargin(width),
                    compactLandscape ? panelY + 72f : height * 0.69f);
            PixelScene.align(modeSummaryText);
            add(modeSummaryText);
            return;
        }
        btnModeSelect = new StyledButton(Chrome.Type.GREY_BUTTON_TR, "", 7) {
            @Override protected void onClick() { showGameModePicker(); }
        };
        btnModeSelect.multiline = true;
        btnModeSelect.icon(Icons.get(Icons.CHALLENGE_GREY));
        btnModeSelect.setRect(buttonX, compactLandscape ? panelY + 72f : height * 0.675f, buttonWidth, 22f);
        add(btnModeSelect);
        modeSummaryText = PixelScene.renderTextBlock(6);
        modeSummaryText.hardlight(0xD7D0C0);
        modeSummaryText.maxWidth((int) (compactLandscape ? panelWidth - 24f : MultiplayerScreenLayout.contentWidth(width)));
        modeSummaryText.setPos(compactLandscape ? panelX + 12f : MultiplayerScreenLayout.horizontalMargin(width),
                compactLandscape ? panelY + 98f : height * 0.715f);
        PixelScene.align(modeSummaryText);
        add(modeSummaryText);
        updateGameModeUi();
    }

    private void showGameModePicker() {
        if (connectionPending || !isHost) return;
        ShatteredPixelDungeon.scene().addToFront(new WndOptions(Messages.get("mode_select_title"),
                Messages.get("mode_select_intro"),
                Messages.get("mode_coop_title"), Messages.get("mode_pvp_title"),
                Messages.get("mode_deathmatch_title"), Messages.get("mode_survival_title")) {
            @Override protected boolean hasInfo(int index) {
                return index >= 0 && index < 4;
            }

            @Override protected void onInfo(int index) {
                GameMode mode;
                switch (index) {
                    case 0: mode = new CoopMode(); break;
                    case 1: mode = new PvPMode(); break;
                    case 2: mode = new DeathmatchMode(); break;
                    case 3: mode = new SurvivalMode(); break;
                    default: return;
                }
                ShatteredPixelDungeon.scene().addToFront(new WndTitledMessage(Icons.get(Icons.INFO),
                        Messages.get(gameModeTitleKey(mode)), Messages.get(gameModeDescriptionKey(mode))));
            }

            @Override protected void onSelect(int index) {
                GameMode mode;
                switch (index) {
                    case 0: mode = new CoopMode(); break;
                    case 1: mode = new PvPMode(); break;
                    case 2: mode = new DeathmatchMode(); break;
                    case 3: mode = new SurvivalMode(); break;
                    default: return;
                }
                MultiplayerManager.getInstance().setGameMode(mode);
                maxPlayers = mode.getMaxPlayers();
                updateGameModeUi();
            }
        });
    }

    private String gameModeTitleKey(GameMode mode) {
        if (mode == null) return "mode_coop_title";
        switch (mode.getModeName()) {
            case "PVP_ARENA": return "mode_pvp_title";
            case "DEATHMATCH": return "mode_deathmatch_title";
            case "SURVIVAL": return "mode_survival_title";
            default: return "mode_coop_title";
        }
    }

    private String gameModeDescriptionKey(GameMode mode) {
        if (mode == null) return "mode_coop_desc";
        switch (mode.getModeName()) {
            case "PVP_ARENA": return "mode_pvp_desc";
            case "DEATHMATCH": return "mode_deathmatch_desc";
            case "SURVIVAL": return "mode_survival_desc";
            default: return "mode_coop_desc";
        }
    }

    private void updateGameModeUi() {
        GameMode mode = MultiplayerManager.getInstance().getGameMode();
        if (mode == null) mode = new CoopMode();
        maxPlayers = mode.getMaxPlayers();
        if (btnModeSelect != null) btnModeSelect.text(Messages.get(gameModeTitleKey(mode)));
        if (modeSummaryText != null && isHost) {
            String summary = Messages.get(gameModeDescriptionKey(mode));
            if (compactLandscape) {
                modeSummaryText.text(summary);
                modeSummaryText.maxWidth(Math.max(1, (int) (roomCodePanelWidth - 8f)));
                modeSummaryText.setPos(roomCodePanelX, roomCodePanelY + 64f);
                PixelScene.align(modeSummaryText);
            } else {
                updateCenteredText(modeSummaryText, summary, Camera.main.height * 0.715f);
            }
        }
    }

    private void toggleLanDiscovery() {
        LANTransport.LANDiscoverySession active = lanDiscoverySession;
        if (active != null && active.isRunning()) {
            cancelLanDiscovery();
            if (btnLanScan != null) btnLanScan.text(Messages.get("lan_scan_hosts"));
            updateLanStatus(Messages.get("lan_discovery_cancelled"));
        } else {
            startLanDiscovery();
        }
    }

    private void startLanDiscovery() {
        if (sceneDestroyed || isHost || localProbeRunning) return;
        discoveredLanHosts.clear();
        lanHostSelected = false;
        updateStartButtonState();
        if (btnLanScan != null) btnLanScan.text(Messages.get("lan_stop_scan"));
        updateLanStatus(Messages.get("lan_searching"));
        final long generation = ++lanDiscoveryGeneration;
        try {
            lanDiscoverySession = LANTransport.discoverHosts(new LANTransport.LANDiscoveryCallback() {
                @Override public void onHostDiscovered(String hostName, String hostIp, int port) {
                    Game.runOnRenderThread(() -> {
                        if (sceneDestroyed || generation != lanDiscoveryGeneration || lanHostSelected
                                || !isValidIPv4(hostIp) || port < 1 || port > 65535) return;
                        for (LanDiscoveredHost host : discoveredLanHosts) {
                            if (host.ip.equals(hostIp) && host.port == port) return;
                        }
                        discoveredLanHosts.add(new LanDiscoveredHost(hostName, hostIp, port));
                        updateLanStatus(Messages.get("lan_hosts_found") + " " + discoveredLanHosts.size());
                    });
                }

                @Override public void onDiscoveryFinished(boolean cancelled, int discoveredHostCount) {
                    Game.runOnRenderThread(() -> {
                        if (sceneDestroyed || generation != lanDiscoveryGeneration) return;
                        if (btnLanScan != null) btnLanScan.text(Messages.get("lan_scan_hosts"));
                        if (cancelled) return;
                        if (discoveredLanHosts.isEmpty()) {
                            updateLanStatus(Messages.get("lan_no_hosts_found"));
                        } else {
                            showLanHostPicker(generation);
                        }
                    });
                }
            });
        } catch (SocketException discoveryFailure) {
            if (btnLanScan != null) btnLanScan.text(Messages.get("lan_scan_hosts"));
            updateLanStatus(Messages.get("lan_discovery_unavailable"));
        }
    }

    private void showLanHostPicker(long generation) {
        if (sceneDestroyed || generation != lanDiscoveryGeneration || discoveredLanHosts.isEmpty()) return;
        final List<LanDiscoveredHost> snapshot = new java.util.ArrayList<>(discoveredLanHosts);
        String[] options = new String[snapshot.size()];
        for (int i = 0; i < snapshot.size(); i++) {
            LanDiscoveredHost host = snapshot.get(i);
            options[i] = host.name + " [" + host.ip + ":" + host.port + "]";
        }
        ShatteredPixelDungeon.scene().addToFront(new WndOptions(Messages.get("lan_choose_host"),
                Messages.get("lan_choose_host_desc"), options) {
            @Override protected void onSelect(int index) {
                if (sceneDestroyed || generation != lanDiscoveryGeneration
                        || index < 0 || index >= snapshot.size()) return;
                LanDiscoveredHost selected = snapshot.get(index);
                lanHostSelected = true;
                targetIp = selected.ip;
                targetPort = selected.port;
                cancelLanDiscovery();
                if (btnLanScan != null) btnLanScan.text(Messages.get("lan_scan_hosts"));
                if (btnEditIp != null) btnEditIp.text(lanJoinAddressLabel());
                updateStartButtonState();
                updateLanStatus(Messages.get("host_found") + ": " + selected.name + " ("
                        + MultiplayerTextFormatting.leftToRight(targetIp + ":" + targetPort) + ")");
            }
        });
    }

    private void updateLanStatus(String message) {
        setConnectionStatusText(message);
    }

    private static final class LanDiscoveredHost {
        final String name;
        final String ip;
        final int port;
        LanDiscoveredHost(String name, String ip, int port) {
            this.name = name == null || name.trim().isEmpty() ? "LAN Host" : name.trim();
            this.ip = ip;
            this.port = port;
        }
    }

    private void startLocalTransportProbe() {
        if (localProbeRunning || sceneDestroyed) return;
        NetworkTransport transport = null;
        try {
            final String transportType = selectedTransportType;
            final String playerId = UUID.randomUUID().toString();
            if ("LAN".equalsIgnoreCase(transportType)) {
                LANTransport lan = new LANTransport();
                transport = lan;
                if (isHost) {
                    lan.startServer(LANTransport.DEFAULT_TCP_PORT, Messages.get("lan_default_host_name"),
                            playerId, null);
                } else {
                    if (!isValidIPv4(targetIp) || targetPort < 1 || targetPort > 65535) {
                        throw new IllegalArgumentException("LAN_ENDPOINT_INVALID");
                    }
                    lan.setLocalPlayerId(playerId);
                }
            } else if ("BLUETOOTH".equalsIgnoreCase(transportType)) {
                BluetoothTransport bluetooth = new BluetoothTransport();
                transport = bluetooth;
                if (!isHost && (targetBluetoothAddress == null || targetBluetoothAddress.trim().isEmpty())) {
                    throw new IllegalStateException("BLUETOOTH_DEVICE_REQUIRED");
                }
            } else {
                return;
            }
            localTransportProbe = transport;
            localProbeRunning = true;
            localProbeConnected = false;
            localProbeStopping = false;
            final long generation = ++localProbeGeneration;
            final NetworkTransport active = transport;
            setSetupControlsEnabled(false);
            if (btnStart != null) {
                btnStart.enable(true);
                btnStart.text(Messages.get("transport_test_disconnect"));
            }
            setConnectionStatus("transport_test_connecting");
            TransportCallback callback = new TransportCallback() {
                @Override public void onConnected() {
                    Game.runOnRenderThread(() -> {
                        if (sceneDestroyed || generation != localProbeGeneration || localTransportProbe != active) return;
                        boolean waitingForLanPeer = "LAN".equalsIgnoreCase(transportType) && isHost;
                        localProbeConnected = !waitingForLanPeer;
                        updateLocalTransportStatus(waitingForLanPeer ? "lan_host_waiting_peer" : "transport_test_connected");
                        if (btnStart != null) {
                            btnStart.enable(true);
                            btnStart.text(Messages.get("transport_test_disconnect"));
                        }
                    });
                }
                @Override public void onDisconnected(String reason) {
                    Game.runOnRenderThread(() -> finishLocalTransportProbe(generation,
                            localProbeStopping ? "transport_test_stopped" : "transport_test_disconnected"));
                }
                @Override public void onMessageReceived(NetworkMessage message) {
                    if (message == null || message.messageType != com.shatteredpixel.shatteredpixeldungeon.multiplayer.MessageType.SESSION) return;
                    Game.runOnRenderThread(() -> {
                        if (!sceneDestroyed && generation == localProbeGeneration && localTransportProbe == active) {
                            localProbeConnected = true;
                            updateLocalTransportStatus("transport_test_connected");
                        }
                    });
                }
                @Override public void onError(Throwable error) {
                    if (Gdx.app != null) Gdx.app.error("SPD-BT-UI", "Transport callback error", error);
                    Game.runOnRenderThread(() -> finishLocalTransportProbe(generation, "transport_test_failed"));
                }
            };
            if (transport instanceof LANTransport) {
                LANTransport lan = (LANTransport) transport;
                String endpoint = isHost ? LANTransport.LOCAL_HOST_ENDPOINT : targetIp + ":" + targetPort;
                lan.connect(endpoint, callback);
            } else {
                String endpoint = isHost ? BluetoothTransport.SERVER_ENDPOINT : targetBluetoothAddress;
                transport.connect(endpoint, callback);
            }
            if (isHost) {
                if ("LAN".equalsIgnoreCase(transportType)) {
                    updateLocalTransportStatus("lan_host_waiting_peer");
                } else {
                    updateLocalTransportStatus("bluetooth_host_waiting_peer");
                }
            } else {
                updateLocalTransportStatus("transport_test_connecting");
            }
        } catch (Exception failure) {
            if (transport != null) {
                try { transport.disconnect(); } catch (RuntimeException ignored) { }
            }
            localTransportProbe = null;
            localProbeRunning = false;
            setSetupControlsEnabled(true);
            showConnectionStartFailure(failure);
            setConnectionStatus("transport_test_failed");
        }
    }

    private void stopLocalTransportProbe() {
        if (!localProbeRunning) return;
        localProbeStopping = true;
        ++localProbeGeneration;
        NetworkTransport active = localTransportProbe;
        localTransportProbe = null;
        localProbeRunning = false;
        localProbeConnected = false;
        if (active != null) {
            try { active.disconnect(); } catch (RuntimeException ignored) { }
        }
        localProbeStopping = false;
        setSetupControlsEnabled(true);
        updateLocalTransportStatus("transport_test_stopped");
        updateLocalTransportButton();
    }

    private void finishLocalTransportProbe(long generation, String messageKey) {
        if (sceneDestroyed || generation != localProbeGeneration || !localProbeRunning) return;
        NetworkTransport active = localTransportProbe;
        localTransportProbe = null;
        localProbeRunning = false;
        localProbeConnected = false;
        ++localProbeGeneration;
        if (active != null) {
            try { active.disconnect(); } catch (RuntimeException ignored) { }
        }
        setSetupControlsEnabled(true);
        updateLocalTransportStatus(messageKey);
        updateLocalTransportButton();
    }

    private void updateLocalTransportStatus(String messageKey) {
        if (messageKey != null) setConnectionStatus(messageKey);
    }

    private void updateLocalTransportButton() {
        if (btnStart == null || "INTERNET".equalsIgnoreCase(selectedTransportType)) return;
        String key;
        if (localProbeRunning) key = "transport_test_disconnect";
        else if ("LAN".equalsIgnoreCase(selectedTransportType)) key = isHost ? "create_room_action" : "join_room_action";
        else key = isHost ? "bluetooth_test_host" : "bluetooth_test_connect";
        btnStart.text(Messages.get(key));
    }

    private void updateBluetoothBrowseButton() {
        if (btnBluetoothScan == null) return;
        BluetoothDeviceDiscoveryController.State state = bluetoothDiscovery == null
                ? BluetoothDeviceDiscoveryController.State.IDLE : bluetoothDiscovery.getState();
        boolean searching = pendingBluetoothDiscovery
                || state == BluetoothDeviceDiscoveryController.State.PREPARING
                || state == BluetoothDeviceDiscoveryController.State.DISCOVERING;
        boolean devicesAvailable = bluetoothDiscovery != null && !bluetoothDiscovery.getDevices().isEmpty();
        boolean peerSelected = targetBluetoothAddress != null
                && targetBluetoothAddress.matches("(?i)^[0-9a-f]{2}(:[0-9a-f]{2}){5}$");
        String label = searching ? "bt_stop_search"
                : peerSelected ? "bt_change_device"
                : devicesAvailable ? "bt_choose_device" : "bt_search_devices";
        btnBluetoothScan.text(Messages.get(label));
        btnBluetoothScan.enable(!connectionPending && !localProbeRunning);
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
        final int searchAgainOption = firstDeviceOption + deviceCount + (hasNext ? 1 : 0);
        final int cancelOption = searchAgainOption + 1;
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
        options[searchAgainOption] = Messages.get("bt_search_again");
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
                if (index == searchAgainOption) {
                    startBluetoothDiscovery();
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
                    updateBluetoothStatus(Messages.get("bt_selected") + " "
                            + MultiplayerTextFormatting.leftToRight(targetBluetoothName));
                    updateBluetoothBrowseButton();
                    updateStartButtonState();
                } catch (IllegalStateException disappeared) {
                    targetBluetoothAddress = "";
                    targetBluetoothName = "";
                    updateBluetoothBrowseButton();
                    updateStartButtonState();
                    showBluetoothError(disappeared.getMessage());
                }
            }
        });
    }
    private void updateBluetoothStatus(String message) {
        setConnectionStatusText(message);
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
                MultiplayerManager manager = MultiplayerManager.getInstance();
                if (isHost) {
                    // Install the authenticated peer listener before the socket can accept a guest.
                    manager.configureLocalLanHost(lan, playerId);
                    lan.startServer(LANTransport.DEFAULT_TCP_PORT,
                            Messages.get("lan_default_host_name"), playerId, null);
                    endpoint = LANTransport.LOCAL_HOST_ENDPOINT;
                } else {
                    if (!isValidIPv4(targetIp) || targetPort < 1 || targetPort > 65535) {
                        throw new IllegalArgumentException("LAN_ENDPOINT_INVALID");
                    }
                    if (!LanRoomInvitation.isValidTicket(lanInvitationTicket)) {
                        throw new IllegalArgumentException("ROOM_INVITATION_TICKET_INVALID");
                    }
                    manager.configureLocalLanGuestInvitationTicket(lanInvitationTicket);
                    lanInvitationTicket = "";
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
            lastConnectionStatusText = null;
            setSetupControlsEnabled(false);
            setConnectionStatus("multiplayer_connection_connecting");
            MultiplayerManager.getInstance().startSession(endpoint, playerId, transport, isHost);
        } catch (Exception startupFailure) {
            if (transport instanceof LANTransport && isHost) {
                MultiplayerManager.getInstance().abortLocalLanHostSetup((LANTransport) transport);
            }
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
        ++localProbeGeneration;
        NetworkTransport probe = localTransportProbe;
        localTransportProbe = null;
        localProbeRunning = false;
        if (probe != null) {
            try { probe.disconnect(); } catch (RuntimeException ignored) { }
        }
        if (!connectionTransitioned) MultiplayerManager.getInstance().endSession();
        bluetoothUiGeneration++;
        if (bluetoothDiscovery != null) { bluetoothDiscovery.dispose(); bluetoothDiscovery = null; }
        lanDiscoveryGeneration++;
        cancelLanDiscovery();
        super.destroy();
    }
}
