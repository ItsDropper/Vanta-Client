package name.vantaclient.client.hudeditor;

import name.vantaclient.client.feature.HudEditorFeature;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class HudEditor {

    public static void extractRenderState(GuiGraphicsExtractor graphics) {

        if (!HudEditorFeature.INSTANCE.isEnabled()) {
            return;
        }


        HudManager.render(graphics);
    }
}