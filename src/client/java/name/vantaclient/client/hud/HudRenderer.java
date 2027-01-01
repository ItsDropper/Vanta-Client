package name.vantaclient.client.hud;

import name.vantaclient.client.hudeditor.HudManager;
import net.minecraft.client.gui.GuiGraphics;

public class HudRenderer {

    public static void render(GuiGraphics graphics) {
        // A replay is for watching; the live HUD would only show the viewer's own numbers.
        if (name.vantaclient.client.replay.ReplayPlayer.get().active()) return;
        HudManager.render(graphics);
    }
}