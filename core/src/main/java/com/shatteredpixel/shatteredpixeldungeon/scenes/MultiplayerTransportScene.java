package com.shatteredpixel.shatteredpixeldungeon.scenes;

import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerConnectionFlow;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerScreenLayout;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.StyledButton;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTitledMessage;
import com.watabou.noosa.Camera;

public class MultiplayerTransportScene extends PixelScene {

    @Override
    public void create() {
        super.create();

        int w = Camera.main.width;
        int h = Camera.main.height;

        RenderedTextBlock title = PixelScene.renderTextBlock(Messages.get("multiplayer_title"), 9);
        title.maxWidth((int) MultiplayerScreenLayout.contentWidth(w));
        title.setPos(MultiplayerScreenLayout.centeredX(w, title.width()), h * 0.10f);
        PixelScene.align(title);
        add(title);

        float buttonWidth = MultiplayerScreenLayout.centeredButtonWidth(w, 200f);
        float buttonX = MultiplayerScreenLayout.centeredX(w, buttonWidth);
        float buttonHeight = 28f;

        StyledButton btnInternet = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("internet_mode")) {
            @Override
            protected void onClick() {
                MultiplayerSetupScene.selectedTransportType = "INTERNET";
                ShatteredPixelDungeon.switchScene(MultiplayerSetupScene.class);
            }
        };
        btnInternet.icon(Icons.get(Icons.ENTER));
        btnInternet.multiline = true;
        btnInternet.setRect(buttonX, h * 0.28f, buttonWidth, buttonHeight);
        add(btnInternet);

        StyledButton btnLAN = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("lan_mode_transport_only")) {
            @Override
            protected void onClick() {
                showTransportBoundary("LAN", "lan_authority_unavailable");
            }
        };
        btnLAN.icon(Icons.get(Icons.ENTER));
        btnLAN.multiline = true;
        btnLAN.setRect(buttonX, h * 0.47f, buttonWidth, buttonHeight);
        add(btnLAN);

        StyledButton btnBluetooth = new StyledButton(Chrome.Type.GREY_BUTTON_TR, Messages.get("bluetooth_mode_transport_only")) {
            @Override
            protected void onClick() {
                showTransportBoundary("BLUETOOTH", "bluetooth_authority_unavailable");
            }
        };
        btnBluetooth.icon(Icons.get(Icons.PREFS));
        btnBluetooth.multiline = true;
        btnBluetooth.setRect(buttonX, h * 0.66f, buttonWidth, buttonHeight);
        add(btnBluetooth);
    }

    private void showTransportBoundary(String transportType, String messageKey) {
        if (MultiplayerConnectionFlow.supportsAuthoritativeRoom(transportType)) {
            MultiplayerSetupScene.selectedTransportType = transportType;
            ShatteredPixelDungeon.switchScene(MultiplayerSetupScene.class);
            return;
        }
        ShatteredPixelDungeon.scene().addToFront(new WndTitledMessage(
                Icons.get(Icons.WARNING), Messages.get("transport_unavailable_title"), Messages.get(messageKey)));
    }
}
