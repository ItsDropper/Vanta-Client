package name.vantaclient.client.hud;

import name.vantaclient.client.gui.VantaText;
import name.vantaclient.client.gui.VantaText.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Poppins text for HUD elements. Positions keep the vanilla convention (the y given is the top of a
 * 9-unit line) so existing layouts do not move; glyphs are rasterised at the screen's real density
 * by {@link VantaText} instead of using Minecraft's pixel font.
 */
public final class HudText {
    private static final float SIZE = 10.0f;
    private static final float LINE_CENTER = 4.5f;

    private HudText() {}

    public static int width(String text) {
        return VantaText.width(text == null ? "" : text, SIZE, Weight.MEDIUM);
    }

    public static void draw(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        if (text == null || text.isEmpty()) return;
        float cy = y + LINE_CENTER;
        // A soft one-pixel shadow keeps the text readable over bright worlds.
        VantaText.draw(g, text, x + 1, cy + 1, SIZE, VantaText.withAlpha(0xFF000000, 0.55f * ((color >>> 24) / 255.0f)), Weight.MEDIUM);
        VantaText.draw(g, text, x, cy, SIZE, color, Weight.MEDIUM);
    }

    public static void drawCentered(GuiGraphicsExtractor g, String text, int centerX, int y, int color) {
        draw(g, text, centerX - width(text) / 2, y, color);
    }
}
