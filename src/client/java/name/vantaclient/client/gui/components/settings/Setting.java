package name.vantaclient.client.gui.components.settings;

import name.vantaclient.client.gui.ClickGuiScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public interface Setting {

    void addWidgets(ClickGuiScreen screen, int x, int y);

    void updateWidgets(int x, int y);

    void extractRenderState(
            GuiGraphicsExtractor graphics,
            ClickGuiScreen screen,
            int x,
            int y
    );

    void clearWidgets(ClickGuiScreen screen);
    int getHeight();

    default void setVisible(boolean visible) {
    }
}