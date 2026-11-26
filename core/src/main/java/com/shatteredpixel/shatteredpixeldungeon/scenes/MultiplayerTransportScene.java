package com.shatteredpixel.shatteredpixeldungeon.scenes;

import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerConnectionFlow;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerScreenLayout;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerSceneStyle;
import com.shatteredpixel.shatteredpixeldungeon.ui.ExitButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.StyledButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTitledMessage;
import com.watabou.noosa.Camera;
import com.watabou.utils.RectF;

public class MultiplayerTransportScene extends PixelScene {

    private static final float PANEL_MARGIN = 5f;

    @Override
    public void create() {
        super.create();

        int width = Camera.main.width;
        int height = Camera.main.height;
        RectF insets = getCommonInsets();
        MultiplayerSceneStyle.addBackdrop(this, width, height);
        MultiplayerSceneStyle.addHeader(this, width, height, "multiplayer_title", "multiplayer_intro");

        ExitButton backButton = new ExitButton();
        backButton.setPos(width - backButton.width() - insets.right - 3, insets.top + 3);
        add(backButton);

        float panelX = PANEL_MARGIN;
        float panelWidth = Math.max(1f, width - PANEL_MARGIN * 2f);
        boolean landscape = landscape();
        float panelY = height * (landscape ? 0.30f : 0.26f);
        float panelHeight = height * (landscape ? 0.60f : 0.67f);
        MultiplayerSceneStyle.addPanel(this, Chrome.Type.WINDOW, panelX, panelY, panelWidth, panelHeight);

        if (landscape) {
            addLandscapeChoices(width, panelX, panelY, panelWidth);
        } else {
            addPortraitChoices(width, panelX, panelY, panelWidth, panelHeight);
        }

        fadeIn();
    }

    private void addPortraitChoices(int screenWidth, float panelX, float panelY, float panelWidth, float panelHeight) {
        float buttonWidth = Math.min(panelWidth - 14f, MultiplayerScreenLayout.centeredButtonWidth(screenWidth, 210f));
        float buttonX = MultiplayerScreenLayout.centeredX(screenWidth, buttonWidth);
        float buttonHeight = 27f;
        float rowStep = (panelHeight - 18f) / 3f;

        addChoice(Messages.get("internet_mode"), Messages.get("internet_mode_desc"),
                MultiplayerSceneStyle.transportIcon("INTERNET"), "INTERNET", null,
                buttonX, panelY + 9f, buttonWidth, buttonHeight, buttonX, panelY + 9f + buttonHeight + 2f, buttonWidth);
        addChoice(Messages.get("lan_mode"), Messages.get("lan_mode_desc"),
                MultiplayerSceneStyle.transportIcon("LAN"), "LAN", null,
                buttonX, panelY + 9f + rowStep, buttonWidth, buttonHeight,
                buttonX, panelY + 9f + rowStep + buttonHeight + 2f, buttonWidth);
        addChoice(Messages.get("bluetooth_mode"), Messages.get("bluetooth_mode_desc"),
                MultiplayerSceneStyle.transportIcon("BLUETOOTH"), "BLUETOOTH", null,
                buttonX, panelY + 9f + rowStep * 2f, buttonWidth, buttonHeight,
                buttonX, panelY + 9f + rowStep * 2f + buttonHeight + 2f, buttonWidth);
    }

    private void addLandscapeChoices(int screenWidth, float panelX, float panelY, float panelWidth) {
        float gap = 4f;
        float inner = panelWidth - 16f;
        float cardWidth = Math.max(1f, (inner - gap * 2f) / 3f);
        float x = panelX + 8f;
        float buttonY = panelY + 11f;
        float buttonHeight = 29f;

        addChoice(Messages.get("internet_mode"), Messages.get("internet_mode_desc"),
                MultiplayerSceneStyle.transportIcon("INTERNET"), "INTERNET", null,
                x, buttonY, cardWidth, buttonHeight, x + 2f, buttonY + buttonHeight + 5f, cardWidth - 4f);
        x += cardWidth + gap;
        addChoice(Messages.get("lan_mode"), Messages.get("lan_mode_desc"),
                MultiplayerSceneStyle.transportIcon("LAN"), "LAN", null,
                x, buttonY, cardWidth, buttonHeight, x + 2f, buttonY + buttonHeight + 5f, cardWidth - 4f);
        x += cardWidth + gap;
        addChoice(Messages.get("bluetooth_mode"), Messages.get("bluetooth_mode_desc"),
                MultiplayerSceneStyle.transportIcon("BLUETOOTH"), "BLUETOOTH", null,
                x, buttonY, cardWidth, buttonHeight, x + 2f, buttonY + buttonHeight + 5f, cardWidth - 4f);
    }

    private void addChoice(String label, String description, com.watabou.noosa.Image icon,
                           String transportType, String unavailableKey,
                           float x, float y, float width, float height,
                           float captionX, float captionY, float captionWidth) {
        StyledButton button = new StyledButton(Chrome.Type.GREY_BUTTON_TR, label, 8) {
            @Override
            protected void onClick() {
                if (unavailableKey == null) {
                    MultiplayerSetupScene.cancelPendingBluetoothSetupOperations();
                    MultiplayerSetupScene.selectedTransportType = transportType;
                    MultiplayerSetupScene.isHost = true;
                    ShatteredPixelDungeon.switchScene(MultiplayerSetupScene.class);
                } else {
                    showTransportBoundary(transportType, unavailableKey);
                }
            }
        };
        button.icon(icon);
        button.multiline = true;
        button.setRect(x, y, width, height);
        if (unavailableKey == null) button.textColor(Window.TITLE_COLOR);
        add(button);

        RenderedTextBlock caption = PixelScene.renderTextBlock(description, 7);
        caption.hardlight(0xDDDDDD);
        caption.maxWidth(Math.max(1, (int) captionWidth));
        caption.setPos(captionX + Math.max(0, (captionWidth - caption.width()) / 2f), captionY);
        PixelScene.align(caption);
        add(caption);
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
