package name.vantaclient.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Picks the Poppins raster density that matches how big text really lands on screen.
 *
 * <p>Minecraft samples font atlases without filtering, so a glyph rasterised at 4x and drawn at
 * 1x is decimated into blocky, shimmering strokes. Each Vanta font therefore has variants
 * ({@code name_x1 .. name_x8}, in half steps up to 4) rasterised at different densities; the closest one to the number of
 * device pixels per font unit is used so glyphs map close to 1:1 onto the screen.
 */
public final class VantaFonts {
    private static final float[] DENSITIES = {1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 3.5f, 4.0f, 5.0f, 6.0f, 8.0f};
    private static final String[] SUFFIXES = {"1", "1_5", "2", "2_5", "3", "3_5", "4", "5", "6", "8"};
    private static final Map<Identifier, Identifier[]> VARIANTS = new ConcurrentHashMap<>();

    private VantaFonts() {}

    /** Number of raster densities; sized for per-density caches. */
    public static int densityCount() {
        return DENSITIES.length;
    }

    /** Index into {@link #DENSITIES} best suited to {@code devicePixelsPerUnit}. */
    public static int densityIndex(float devicePixelsPerUnit) {
        float wanted = Float.isFinite(devicePixelsPerUnit) ? devicePixelsPerUnit : 1.0f;
        for (int i = 0; i < DENSITIES.length; i++) {
            if (DENSITIES[i] >= wanted * 0.96f) return i;
        }
        return DENSITIES.length - 1;
    }

    /** Variant of a {@code vanta:} font for the given screen density; other fonts pass through. */
    public static Identifier variant(Identifier base, float devicePixelsPerUnit) {
        if (base == null || !"vanta".equals(base.getNamespace())) return base;
        if (base.getPath().contains("_x")) return base;
        int index = densityIndex(devicePixelsPerUnit);
        Identifier[] list = VARIANTS.computeIfAbsent(base, id -> {
            Identifier[] created = new Identifier[DENSITIES.length];
            for (int i = 0; i < created.length; i++) {
                created[i] = Identifier.fromNamespaceAndPath("vanta", id.getPath() + "_x" + SUFFIXES[i]);
            }
            return created;
        });
        return list[index];
    }

    private static final String WARM_TEXT;
    static {
        StringBuilder sb = new StringBuilder();
        for (char c = 32; c < 127; c++) sb.append(c);
        sb.append("\u2026\u00b7\u2022");
        WARM_TEXT = sb.toString();
    }
    private static final float[] WARM_SIZES = {11, 12, 13, 14, 15, 17, 18, 20, 24};
    private static final String[] WARM_FONTS = {"ui", "medium", "bold"};
    private static final java.util.Set<String> WARMED = new java.util.HashSet<>();
    private static float warmedGui = -1.0f;

    /**
     * Bakes glyphs for the sizes Vanta screens use, one font and density per call and off screen,
     * so the first open of a menu does not stall while hundreds of glyphs are rasterised at once.
     */
    public static void warmStep(GuiGraphicsExtractor g, Font font, float gui) {
        if (g == null || font == null || !(gui > 0.0f)) return;
        if (gui != warmedGui) {
            warmedGui = gui;
            WARMED.clear();
        }
        for (float size : WARM_SIZES) {
            int index = densityIndex(gui * size / 13.0f);
            for (String name : WARM_FONTS) {
                String key = name + index;
                if (!WARMED.add(key)) continue;
                Identifier id = variant(Identifier.fromNamespaceAndPath("vanta", name), DENSITIES[index]);
                FontDescription description = new FontDescription.Resource(id);
                Component text = Component.literal(WARM_TEXT).withStyle(style -> style.withFont(description));
                // Nearly transparent and above the screen edge: baked, never visible.
                g.text(font, text, 0, -64, 0x04FFFFFF, false);
                return;
            }
        }
    }
}
