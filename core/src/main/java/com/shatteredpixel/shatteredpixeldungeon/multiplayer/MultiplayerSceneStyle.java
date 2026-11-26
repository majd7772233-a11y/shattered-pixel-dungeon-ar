package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.TitleBackground;
import com.shatteredpixel.shatteredpixeldungeon.windows.IconTitle;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.NinePatch;
import com.watabou.noosa.Image;

/** Visual building blocks shared by multiplayer menu scenes. */
public final class MultiplayerSceneStyle {

    private MultiplayerSceneStyle() {
    }

    public static void addBackdrop(PixelScene scene, int width, int height) {
        scene.add(new TitleBackground(width, height));
        scene.add(new ColorBlock(width, height, 0x55000000));
    }

    public static float addHeader(PixelScene scene, int width, int height, String titleKey, String subtitleKey) {
        IconTitle title = new IconTitle(Icons.CONTROLLER.get(), Messages.get(titleKey));
        float titleWidth = title.reqWidth();
        title.setSize(titleWidth, 16);
        title.setPos((width - titleWidth) / 2f, Math.max(4f, height * 0.055f));
        PixelScene.align(title);
        scene.add(title);

        RenderedTextBlock subtitle = PixelScene.renderTextBlock(Messages.get(subtitleKey), 8);
        subtitle.hardlight(0xE0E0E0);
        subtitle.maxWidth((int) MultiplayerScreenLayout.contentWidth(width));
        float subtitleWidth = Math.min(subtitle.width(), MultiplayerScreenLayout.contentWidth(width));
        subtitle.setPos((width - subtitleWidth) / 2f, title.bottom() + 4f);
        PixelScene.align(subtitle);
        scene.add(subtitle);
        return subtitle.bottom();
    }

    public static Image transportIcon(String transportType) {
        String asset;
        if ("LAN".equalsIgnoreCase(transportType)) {
            asset = Assets.Interfaces.MULTIPLAYER_LAN;
        } else if ("BLUETOOTH".equalsIgnoreCase(transportType)) {
            asset = Assets.Interfaces.MULTIPLAYER_BLUETOOTH;
        } else {
            asset = Assets.Interfaces.MULTIPLAYER_WIFI;
        }
        Image icon = new Image(asset);
        icon.scale.set(0.40f);
        return icon;
    }

    public static NinePatch addPanel(PixelScene scene, Chrome.Type type, float x, float y, float width, float height) {
        NinePatch panel = Chrome.get(type);
        panel.x = x;
        panel.y = y;
        panel.size(width, height);
        scene.add(panel);
        return panel;
    }

    public static RenderedTextBlock addCaption(PixelScene scene, String text, float x, float y, float width, int size) {
        RenderedTextBlock caption = PixelScene.renderTextBlock(text, size);
        caption.hardlight(0xDDDDDD);
        caption.maxWidth(Math.max(1, (int) width));
        caption.setPos(x + Math.max(0, (width - caption.width()) / 2f), y);
        PixelScene.align(caption);
        scene.add(caption);
        return caption;
    }
}
