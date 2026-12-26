package name.vantaclient.client.hud;

import name.vantaclient.client.config.VantaClientPreferences.HudStyle;
import name.vantaclient.client.gui.VantaText;
import name.vantaclient.client.gui.VantaText.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Poppins text for HUD elements. Positions keep the vanilla convention (the y given is the top of a
 * 9-unit line) so existing layouts do not move; glyphs are rasterised at the screen's real density
 * by {@link VantaText} instead of using Minecraft's pixel font.
 *
 * <p>While an element is being measured or drawn its {@link HudStyle} applies to text drawn here.</p>
 */
public final class HudText {
    /** The default text colour. Only text drawn in this colour takes the player's chosen colour. */
    public static final int INK = 0xFFF6F4EE;

    private static final float SIZE = 10.0f;
    private static final float LINE_CENTER = 4.5f;

    private static HudStyle style;

    private HudText() {}

    /** Applies a style until the returned previous one is restored. */
    public static HudStyle use(HudStyle next) {
        HudStyle previous = style;
        style = next;
        return previous;
    }

    public static int width(String text) {
        return VantaText.width(shown(text), SIZE, Weight.MEDIUM);
    }

    public static void draw(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        String shown = shown(text);
        if (shown.isEmpty()) return;
        if (style != null && color == INK) {
            if (style.rainbow) color = rainbow(x);
            else if (style.textColor != 0) color = style.textColor;
        }
        float cy = y + LINE_CENTER;
        if (style == null || !style.noShadow) {
            // A soft one-pixel shadow keeps the text readable over bright worlds.
            VantaText.draw(g, shown, x + 1, cy + 1, SIZE,
                    VantaText.withAlpha(0xFF000000, 0.55f * ((color >>> 24) / 255.0f)), Weight.MEDIUM);
        }
        VantaText.draw(g, shown, x, cy, SIZE, color, Weight.MEDIUM);
    }

    public static void drawCentered(GuiGraphicsExtractor g, String text, int centerX, int y, int color) {
        draw(g, text, centerX - width(text) / 2, y, color);
    }

    /**
     * Red through yellow to green for the first number after the label, when the player asked for it.
     * {@code worst} may be larger than {@code best}, as it is for ping.
     */
    public static int byValue(String text, double worst, double best) {
        if (style == null || !style.colorByValue) return INK;
        int start = 0;
        while (start < text.length() && !Character.isDigit(text.charAt(start))) start++;
        int end = start;
        while (end < text.length() && (Character.isDigit(text.charAt(end)) || text.charAt(end) == '.')) end++;
        if (start == end) return INK;
        double quality = (Double.parseDouble(text.substring(start, end)) - worst) / (best - worst);
        quality = Math.max(0.0, Math.min(1.0, quality));
        int red = quality < 0.5 ? 0xFF : (int) Math.round(0xFF - (quality - 0.5) * 2 * (0xFF - 0x6E));
        int green = quality < 0.5 ? (int) Math.round(0x6B + quality * 2 * (0xD9 - 0x6B)) : 0xD9 + (int) Math.round((quality - 0.5) * 2 * 0x10);
        return 0xFF000000 | red << 16 | green << 8 | 0x68;
    }

    /** Labels are separated from their value by two spaces. */
    private static String shown(String text) {
        if (text == null) return "";
        if (style == null || !style.hideLabel) return text;
        int gap = text.indexOf("  ");
        return gap > 0 ? text.substring(gap + 2) : text;
    }

    private static int rainbow(int x) {
        float hue = (System.currentTimeMillis() % 4_000L) / 4_000.0f + x / 400.0f;
        return 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.6f, 1.0f);
    }
}
