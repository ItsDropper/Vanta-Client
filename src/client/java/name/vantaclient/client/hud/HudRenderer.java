package name.vantaclient.client.hud;

import name.vantaclient.client.hudeditor.HudManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class HudRenderer {

    public static void extractRenderState(GuiGraphicsExtractor graphics) {
        HudManager.render(graphics);
    }
}