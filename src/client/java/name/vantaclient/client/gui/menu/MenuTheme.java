package name.vantaclient.client.gui.menu;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.compose.typography.VantaTypography;
import name.vantaclient.client.gui.framework.UiPreferences;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Visual tokens and text helpers for the Vanta menu shell.
 *
 * Everything the menu draws by hand (cards, chips, the keyboard map) resolves colours,
 * fonts and the accent from here so the pages stay consistent with each other.
 */
public final class MenuTheme {
    private MenuTheme() {}

    public static final Identifier FONT_UI = Identifier.fromNamespaceAndPath("vanta", "ui");
    public static final Identifier FONT_MEDIUM = Identifier.fromNamespaceAndPath("vanta", "medium");
    public static final Identifier FONT_HEADING = Identifier.fromNamespaceAndPath("vanta", "heading");
    public static final Identifier FONT_SMALL = Identifier.fromNamespaceAndPath("vanta", "small");

    public static final int SIZE_UI = 13;
    public static final int SIZE_HEADING = 26;
    public static final int SIZE_SMALL = 11;

    // Dark palette (default) and light palette; pick through the accessors below.
    private static final int[] DARK = {
            0xB8131416, 0x59000000, 0x9E141517, 0xB41D1E20, 0x92141517, 0xB0191A1C,
            0x2EFFFFFF, 0x1AFFFFFF, 0xFFECEAE4, 0xFFA3A19A, 0xFF85837C, 0xFF4B4C4E};
    private static final int[] LIGHT = {
            0xE8F4F6FA, 0x12141C2C, 0xB8FFFFFF, 0xE6FFFFFF, 0xA8FFFFFF, 0xD0FFFFFF,
            0x2A141C2C, 0x16141C2C, 0xFF10141C, 0xFF475162, 0xFF7B8495, 0xFFB5BBC7};
    public static final int DANGER = 0xFFE5484D;

    public static boolean light() { return UiPreferences.get().light(); }
    private static int token(int i) { return (light() ? LIGHT : DARK)[i]; }

    public static int panelBase() { return token(0); }
    public static int sidebar() { return token(1); }
    public static int card() { return token(2); }
    public static int cardHover() { return token(3); }
    public static int row() { return token(4); }
    public static int field() { return token(5); }
    public static int line() { return token(6); }
    public static int lineSoft() { return token(7); }
    /** Primary text colour. */
    public static int ink() { return token(8); }
    public static int textDim() { return token(9); }
    public static int textMuted() { return token(10); }
    public static int neutralDot() { return token(11); }

    /** Border colour for cards: faint at rest, stronger when hovered. */
    public static int border(boolean hovered) { return hovered ? borderHover() : borderRest(); }
    public static int borderRest() { return light() ? 0x2E141C2C : 0x26FFFFFF; }
    public static int borderHover() { return light() ? 0x52141C2C : 0x47FFFFFF; }

    /** Base colour for translucent hover washes: white on dark, ink on light. */
    public static int wash() { return light() ? 0xFF141C2C : 0xFFFFFFFF; }

    /** Pushes a status colour toward the readable end of the scheme (lighter on dark, deeper on light). */
    public static int lift(int color, float amount) {
        return light() ? mix(color, 0xFF000000, amount * 0.7f) : mix(color, 0xFFFFFFFF, amount);
    }

    /** Maps a hand-written dark-theme neutral onto the active theme; saturated colours are left alone. */
    public static int t(int color) { return VantaUiTheme.adapt(color); }

    /** Panel colour whose alpha follows the user's panel opacity preference. */
    public static int panel() {
        double opacity = VantaClientPreferences.get().panelOpacity;
        if (!Double.isFinite(opacity)) opacity = 0.85;
        opacity = Math.max(0.72, Math.min(0.98, opacity));
        // Preference 0.85 maps to the reference alpha; the range stays see-through enough to show the blur.
        int alpha = Math.round(((panelBase() >>> 24) & 0xFF) * (float) (opacity / 0.85));
        return (panelBase() & 0x00FFFFFF) | (Math.min(light() ? 248 : 236, alpha) << 24);
    }

    /** Slightly deeper tint for the bottom of the shell so the glass reads as lit from above. */
    public static int panelBottom() {
        return light() ? mix(panel(), 0xFFDCE2EC, 0.35f) : mix(panel(), 0xFF07080A, 0.25f);
    }

    public static int accent() {
        return VantaClientPreferences.get().accent.color();
    }

    /** Linear blend between two ARGB colours. */
    public static int mix(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int a = Math.round(((from >>> 24) & 255) * (1.0f - t) + ((to >>> 24) & 255) * t);
        int r = Math.round(((from >>> 16) & 255) * (1.0f - t) + ((to >>> 16) & 255) * t);
        int g = Math.round(((from >>> 8) & 255) * (1.0f - t) + ((to >>> 8) & 255) * t);
        int b = Math.round((from & 255) * (1.0f - t) + (to & 255) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int alpha(int color, int alpha) {
        return VantaUiTheme.withAlpha(color, alpha);
    }

    /**
     * Top edge for text of {@code size} px whose capital letters are centred on {@code centerY}.
     * Minecraft puts the baseline of TTF text 7 units below the draw position, and Poppins
     * capitals are about 0.7 em tall, so the cap centre sits at {@code top + 7 - 0.35 * size}.
     */
    public static int textTop(int centerY, int size) {
        return centerY - 7 + Math.round(size * 0.35f);
    }

    public static int sizeOf(Identifier fontId) {
        if (FONT_HEADING.equals(fontId)) return SIZE_HEADING;
        if (FONT_SMALL.equals(fontId)) return SIZE_SMALL;
        return SIZE_UI;
    }

    public static int width(Font font, String text, Identifier fontId) {
        return VantaTypography.textWidth(font, text == null ? "" : text, fontId);
    }

    private record FitKey(String text, int maxWidth, Identifier fontId, boolean vector) {}

    // Cards and rows fit the same names every frame; remember the answers.
    private static final java.util.Map<FitKey, String> FITTED = new java.util.HashMap<>();

    public static String fit(Font font, String text, int maxWidth, Identifier fontId) {
        if (text == null) return "";
        FitKey key = new FitKey(text, maxWidth, fontId, name.vantaclient.client.gui.nvg.Vg.surface());
        String cached = FITTED.get(key);
        if (cached != null) return cached;
        String result;
        if (width(font, text, fontId) <= maxWidth) {
            result = text;
        } else {
            String ellipsis = "…";
            int ellipsisWidth = width(font, ellipsis, fontId);
            String clipped = VantaTypography.fitText(font, text, Math.max(0, maxWidth - ellipsisWidth), fontId);
            result = clipped.isEmpty() ? "" : clipped.stripTrailing() + ellipsis;
        }
        if (FITTED.size() > 2048) FITTED.clear();
        FITTED.put(key, result);
        return result;
    }

    /** Draws text with its left edge at {@code x}, vertically centred on {@code centerY}. */
    public static void text(GuiGraphicsExtractor graphics, Font font, String text, int x, int centerY,
                            int color, Identifier fontId) {
        if (text == null || text.isEmpty()) return;
        float top = textTop(centerY, sizeOf(fontId));
        if (name.vantaclient.client.gui.nvg.Vg.surface()) {
            name.vantaclient.client.gui.nvg.Vg.text(graphics, fontId, false, text, x, Math.round(top), color);
            return;
        }
        var pose = graphics.pose();
        float gui = (float) net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        float sx = pose.m00();
        float sy = pose.m11();
        if (gui > 0f && sx > 0.0001f && sy > 0.0001f) {
            // Land the glyph origin on a whole device pixel so nearest-sampled glyph quads stay crisp
            // at fractional zoom levels instead of smearing across two pixel rows.
            float snappedX = (Math.round((sx * x + pose.m20()) * gui) / gui - pose.m20()) / sx;
            float snappedY = (Math.round((sy * top + pose.m21()) * gui) / gui - pose.m21()) / sy;
            if (Float.isFinite(snappedX) && Float.isFinite(snappedY)) {
                pose.pushMatrix();
                pose.translate(snappedX, snappedY);
                graphics.text(font, VantaTypography.styledText(text, fontId), 0, 0, color, false);
                pose.popMatrix();
                return;
            }
        }
        graphics.text(font, VantaTypography.styledText(text, fontId), x, Math.round(top), color, false);
    }

    public static void textCentered(GuiGraphicsExtractor graphics, Font font, String text, int centerX,
                                    int centerY, int color, Identifier fontId) {
        if (text == null || text.isEmpty()) return;
        text(graphics, font, text, centerX - width(font, text, fontId) / 2, centerY, color, fontId);
    }

    public static void textRight(GuiGraphicsExtractor graphics, Font font, String text, int rightX,
                                 int centerY, int color, Identifier fontId) {
        if (text == null || text.isEmpty()) return;
        text(graphics, font, text, rightX - width(font, text, fontId), centerY, color, fontId);
    }

    public static void gradient(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, int top, int bottom) {
        VantaUiTheme.fillSquircleGradient(graphics, x, y, w, h, radius, top, bottom);
    }

    /** Accent button fill: lighter at the top, deeper at the bottom, brighter on hover. */
    public static void accentFill(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, float hover) {
        int accent = accent();
        int top = mix(accent, 0xFFFFFFFF, 0.12f + 0.12f * hover);
        int bottom = mix(accent, 0xFF000000, 0.16f - 0.10f * hover);
        name.vantaclient.client.gui.nvg.Vg.glow(graphics, x, y + 2, w, h - 2, radius, 18 + 8 * hover,
                alpha(accent, Math.round(110 + 90 * hover)));
        gradient(graphics, x, y, w, h, radius, top, bottom);
        // A lit top edge, brightest in the middle.
        name.vantaclient.client.gui.nvg.Vg.light(graphics, x, y, w, h, radius, x + w / 2.0f, y,
                Math.max(w * 0.7f, 24.0f), 1.0f, 0x99FFFFFF);
    }

    /** Each category has its own light colour, so a grid of mods reads at a glance. */
    public static int hue(ModEntry.Group group) {
        int color = switch (group) {
            case PERFORMANCE -> 0xFF2FD99A;
            case HUD -> 0xFF4C9BFF;
            case UTILITY -> 0xFFFFA94D;
            case QUALITY_OF_LIFE -> 0xFFA888FF;
            case OTHER -> 0xFFFF6FA5;
        };
        return light() ? mix(color, 0xFF000000, 0.22f) : color;
    }

    /**
     * A surface lit by the cursor: a wash under the pointer and a border that catches the light, so
     * neighbouring surfaces glow faintly as the pointer passes them.
     */
    public static void cursorLight(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius,
                                   int mouseX, int mouseY, int color) {
        name.vantaclient.client.gui.nvg.Vg.light(graphics, x, y, w, h, radius, mouseX, mouseY, 190, 0,
                alpha(color, light() ? 22 : 30));
        name.vantaclient.client.gui.nvg.Vg.light(graphics, x, y, w, h, radius, mouseX, mouseY, 170, 1.25f,
                alpha(color, 235));
    }

    /** Soft depth and coloured light around a window; drawn before the window's own body. */
    public static void halo(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, int tint) {
        boolean day = light();
        name.vantaclient.client.gui.nvg.Vg.glow(graphics, x, y + 14, w, h - 14, radius, 70,
                day ? 0x66000000 : 0xD9000000);
        name.vantaclient.client.gui.nvg.Vg.glow(graphics, x, y, w, h, radius, 44, alpha(tint, day ? 46 : 60));
        if (!name.vantaclient.client.gui.nvg.Vg.surface()) {
            fill(graphics, x - 3, y + 4, w + 6, h + 4, radius + 4, 0x1E000000);
        }
    }

    /** Light spilling across a window from its top left, a lit top edge, and the cursor on its border. */
    public static void shine(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, int tint,
                             int mouseX, int mouseY) {
        boolean day = light();
        aurora(graphics, x, y, w, h, radius, tint);
        name.vantaclient.client.gui.nvg.Vg.light(graphics, x, y, w, h, radius, x + 90, y + 20, w * 0.55f, 0,
                alpha(tint, day ? 30 : 56));
        name.vantaclient.client.gui.nvg.Vg.light(graphics, x, y, w, h, radius, x + w, y + h, w * 0.5f, 0,
                alpha(mix(tint, 0xFF8B5CF6, 0.65f), day ? 20 : 36));
        name.vantaclient.client.gui.nvg.Vg.light(graphics, x, y, w, h, radius, x + 90, y, w * 0.6f, 1.25f,
                alpha(tint, 255));
        name.vantaclient.client.gui.nvg.Vg.light(graphics, x, y, w, h, radius, mouseX, mouseY, 240, 1.25f,
                alpha(tint, 190));
    }

    /** Colour that drifts slowly across a window; it holds still when animations are off. */
    private static void aurora(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, int tint) {
        double time = name.vantaclient.client.config.VantaClientPreferences.get().animations
                ? (System.nanoTime() % 3_600_000_000_000L) / 1_000_000_000.0 : 0.0;
        int strength = light() ? 14 : 30;
        float ax = x + w * (float) (0.62 + 0.28 * Math.sin(time * 0.21));
        float ay = y + h * (float) (0.30 + 0.22 * Math.cos(time * 0.17));
        name.vantaclient.client.gui.nvg.Vg.light(graphics, x, y, w, h, radius, ax, ay, w * 0.42f, 0,
                alpha(mix(tint, 0xFF22D3EE, 0.55f), strength));
        float bx = x + w * (float) (0.36 + 0.30 * Math.cos(time * 0.13));
        float by = y + h * (float) (0.78 + 0.18 * Math.sin(time * 0.19));
        name.vantaclient.client.gui.nvg.Vg.light(graphics, x, y, w, h, radius, bx, by, w * 0.40f, 0,
                alpha(mix(tint, 0xFFEC4899, 0.6f), strength));
    }

    /** A complete floating window: depth, glass body, hairline edge and light. */
    public static void window(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius,
                              int mouseX, int mouseY) {
        halo(graphics, x, y, w, h, radius, accent());
        gradient(graphics, x, y, w, h, radius, panel(), panelBottom());
        outline(graphics, x, y, w, h, radius, t(0x2AFFFFFF));
        shine(graphics, x, y, w, h, radius, accent(), mouseX, mouseY);
    }

    public static void fill(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, int color) {
        VantaUiTheme.fillSquircle(graphics, x, y, w, h, radius, color);
    }

    public static void outline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, int color) {
        VantaUiTheme.outlineSquircle(graphics, x, y, w, h, radius, color);
    }

    /** Filled circle approximated by the shared squircle primitive with a full radius. */
    public static void dot(GuiGraphicsExtractor graphics, int cx, int cy, int diameter, int color) {
        int r = diameter / 2;
        VantaUiTheme.fillSquircle(graphics, cx - r, cy - r, diameter, diameter, r, color);
    }
}
