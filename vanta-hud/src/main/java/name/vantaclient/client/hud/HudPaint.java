package name.vantaclient.client.hud;

import name.vantaclient.client.gui.nvg.Vg;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Vector shapes for HUDs. In the world they are drawn by NanoVG beneath the GUI; in library previews,
 * or where NanoVG is unavailable, they fall back to plain rectangles.
 */
public final class HudPaint {
    private static final float RADIUS = 4.0f;

    private static boolean preview;

    private HudPaint() {}

    /** Previews sit on top of other vector chrome, so their shapes must stay in the GUI layer. */
    public static boolean preview(boolean next) {
        boolean previous = preview;
        preview = next;
        return previous;
    }

    public static boolean isPreview() {
        return preview;
    }

    private static boolean inline;

    /** Mod tiles draw previews straight onto the menu's vector surface, in order with the tile. */
    public static boolean inline(boolean next) {
        boolean previous = inline;
        inline = next;
        return previous;
    }

    /** A rounded rectangle. */
    public static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, int argb) {
        if (w <= 0 || h <= 0) return;
        if (inline && Vg.surface()) {
            Vg.roundRect(g, x, y, w, h, radius, argb);
        } else if (!preview && Vg.beginUnderlay()) {
            Vg.roundRect(g, x, y, w, h, radius, argb);
            Vg.endUnderlay();
        } else {
            g.fill(x, y, x + w, y + h, argb);
        }
    }

    /** A HUD background: soft shadow, rounded body and a hairline edge. */
    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int argb) {
        if (w <= 0 || h <= 0) return;
        if (preview || !Vg.beginUnderlay()) {
            g.fill(x, y, x + w, y + h, argb);
            return;
        }
        for (int spread = 3; spread >= 1; spread--) {
            Vg.roundRect(g, x - spread, y - spread + 1, w + spread * 2, h + spread * 2,
                    RADIUS + spread, 0x10000000);
        }
        Vg.roundRect(g, x, y, w, h, RADIUS, lighten(argb, 10), argb);
        Vg.stroke(g, x, y, w, h, RADIUS, 0.5f, 0x1FFFFFFF);
        Vg.endUnderlay();
    }

    /** Blends two colours, including their alpha. */
    public static int mix(int from, int to, float amount) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = from >>> shift & 0xFF, b = to >>> shift & 0xFF;
            result |= Math.round(a + (b - a) * amount) << shift;
        }
        return result;
    }

    private static int lighten(int argb, int by) {
        int red = Math.min(255, (argb >>> 16 & 0xFF) + by);
        int green = Math.min(255, (argb >>> 8 & 0xFF) + by);
        int blue = Math.min(255, (argb & 0xFF) + by);
        return argb & 0xFF000000 | red << 16 | green << 8 | blue;
    }
}
