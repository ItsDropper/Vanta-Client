package name.vantaclient.client.gui.nvg;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.mojang.blaze3d.platform.NativeImage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Immediate-mode vector drawing API for the Vanta menu. Callers pass the same GuiGraphicsExtractor and logical
 * coordinates they always used; the current pose is baked into device-pixel coordinates and the shape is
 * appended to a flat command buffer that {@link NanoVgContext} replays after the GUI pass. Nothing is
 * allocated per call once the buffer has grown.
 */
public final class Vg {
    static final int FILL = 1, STROKE = 2, TEXT = 3, SCISSOR_PUSH = 4, SCISSOR_POP = 5, LINE = 6,
            DISC = 7, ARC = 8, POLY = 9, IMAGE = 10, FILL_HOLE = 11,
            LIGHT = 12, GLOW = 13;
    private static final int MAX_FLOATS = 4_000_000;

    private static int depth;
    private static float[] buf = new float[1 << 14];
    private static int len;
    private static List<String> strings = new ArrayList<>();

    // The second buffer: shapes replayed beneath Minecraft's GUI instead of over it.
    private static float[] otherBuf = new float[1 << 12];
    private static int otherLen;
    private static List<String> otherStrings = new ArrayList<>();

    private static float sx = 1, sy = 1, tx, ty;

    private Vg() {}

    /** Marks the start of a surface that renders through NanoVG (nesting allowed). */
    public static void enter() {
        depth++;
    }

    public static void exit() {
        if (depth > 0) depth--;
    }

    /** True while a vector surface is active and NanoVG is usable on this machine. */
    public static boolean surface() {
        return depth > 0 && NanoVgContext.available();
    }

    /**
     * Starts recording shapes that are drawn under the whole GUI, so text, items, chat and screens stay
     * on top of them. Returns false when NanoVG cannot draw; then draw with GuiGraphicsExtractor and do not
     * call {@link #endUnderlay()}.
     */
    public static boolean beginUnderlay() {
        if (!NanoVgContext.available()) return false;
        swap();
        return true;
    }

    public static void endUnderlay() {
        swap();
    }

    static void swap() {
        float[] floats = buf;
        buf = otherBuf;
        otherBuf = floats;
        int length = len;
        len = otherLen;
        otherLen = length;
        List<String> list = strings;
        strings = otherStrings;
        otherStrings = list;
    }

    static boolean hasCommands() {
        return len > 0;
    }

    static void discard() {
        len = 0;
        strings.clear();
    }

    static void replay(VgBackend context) {
        int p = 0, stringIndex = 0;
        while (p < len) {
            int op = (int) buf[p++];
            String text = null;
            if (op == TEXT || op == IMAGE) text = strings.get(stringIndex++);
            context.execute(op, buf, p, op == TEXT ? text : null, op == IMAGE ? text : null);
            p += size(op, buf, p);
        }
    }

    private static int size(int op, float[] a, int p) {
        return switch (op) {
            case FILL -> 12;
            case STROKE -> 8;
            case TEXT -> 6;
            case SCISSOR_PUSH -> 4;
            case LINE -> 7;
            case DISC -> 5;
            case ARC -> 8;
            case POLY -> 5 + 2 * (int) a[p];
            case IMAGE -> 5;
            case LIGHT -> 11;
            case GLOW -> 8;
            case FILL_HOLE -> 10 + 4 * (int) a[p + 9];
            default -> 0;
        };
    }

    // ---- recording ----

    private static void bind(GuiGraphicsExtractor g) {
        var pose = g.pose();
        float gui = (float) Minecraft.getInstance().getWindow().getGuiScale();
        sx = pose.m00() * gui;
        sy = pose.m11() * gui;
        tx = pose.m20() * gui;
        ty = pose.m21() * gui;
    }

    private static int reserve(int op, int floats) {
        if (len + floats + 1 > buf.length) {
            if (buf.length >= MAX_FLOATS) return -1;
            buf = Arrays.copyOf(buf, buf.length * 2);
        }
        buf[len++] = op;
        int p = len;
        len += floats;
        return p;
    }

    private static void color(int p, int argb) {
        buf[p] = argb >>> 16;
        buf[p + 1] = argb & 0xFFFF;
    }

    private static float snapX(float x) {
        return Math.round(x * sx + tx);
    }

    private static float snapY(float y) {
        return Math.round(y * sy + ty);
    }

    /** Pixel-aligned rectangle with GuiGraphicsExtractor.fill semantics. */
    public static void fillRect(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int argb) {
        if ((argb >>> 24) == 0 || x2 <= x1 || y2 <= y1) return;
        bind(g);
        float l = snapX(x1), t = snapY(y1);
        put(FILL, l, t, Math.max(1.0f, snapX(x2) - l), Math.max(1.0f, snapY(y2) - t), 0, 0, 0, 0, argb, argb);
    }

    public static void fillGradientRect(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom) {
        if (x2 <= x1 || y2 <= y1) return;
        bind(g);
        float l = snapX(x1), t = snapY(y1);
        put(FILL, l, t, Math.max(1.0f, snapX(x2) - l), Math.max(1.0f, snapY(y2) - t), 0, 0, 0, 0, top, bottom);
    }

    public static void roundRect(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, int argb) {
        roundRect(g, x, y, w, h, radius, argb, argb);
    }

    public static void roundRect(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, int top, int bottom) {
        sides(g, x, y, w, h, radius, top, bottom, true, true);
    }

    /** Vertical gradient rounded rectangle whose left and/or right corners can be left square. */
    public static void sides(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, int top, int bottom,
                             boolean roundLeft, boolean roundRight) {
        if (w <= 0 || h <= 0 || ((top >>> 24) == 0 && (bottom >>> 24) == 0)) return;
        bind(g);
        float l = snapX(x), t = snapY(y);
        float dw = Math.max(1.0f, snapX(x + w) - l), dh = Math.max(1.0f, snapY(y + h) - t);
        float r = Math.min(radius * sx, Math.min(dw, dh) / 2.0f);
        put(FILL, l, t, dw, dh, roundLeft ? r : 0, roundRight ? r : 0, roundRight ? r : 0, roundLeft ? r : 0,
                top, bottom);
    }

    public static void stroke(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, float thickness, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
        bind(g);
        float l = snapX(x), t = snapY(y);
        float dw = Math.max(1.0f, snapX(x + w) - l), dh = Math.max(1.0f, snapY(y + h) - t);
        int p = reserve(STROKE, 8);
        if (p < 0) return;
        buf[p] = l;
        buf[p + 1] = t;
        buf[p + 2] = dw;
        buf[p + 3] = dh;
        buf[p + 4] = Math.min(radius * sx, Math.min(dw, dh) / 2.0f);
        buf[p + 5] = Math.max(1.0f, Math.round(thickness * sx));
        color(p + 6, argb);
    }

    /**
     * A rounded rectangle lit by a point light: {@code argb} at (lx, ly), fading to nothing {@code reach}
     * units away. A positive {@code thickness} lights only the border. Drawn only on vector surfaces.
     */
    public static void light(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, float lx, float ly,
                             float reach, float thickness, int argb) {
        if (!surface() || w <= 0 || h <= 0 || reach <= 0 || (argb >>> 24) == 0) return;
        // Nothing to draw when the light does not reach the rectangle.
        float nx = Math.max(x - lx, Math.max(0, lx - (x + w))), ny = Math.max(y - ly, Math.max(0, ly - (y + h)));
        if (nx * nx + ny * ny >= reach * reach) return;
        bind(g);
        float l = snapX(x), t = snapY(y);
        float dw = Math.max(1.0f, snapX(x + w) - l), dh = Math.max(1.0f, snapY(y + h) - t);
        int p = reserve(LIGHT, 11);
        if (p < 0) return;
        buf[p] = l;
        buf[p + 1] = t;
        buf[p + 2] = dw;
        buf[p + 3] = dh;
        buf[p + 4] = Math.min(radius * sx, Math.min(dw, dh) / 2.0f);
        buf[p + 5] = lx * sx + tx;
        buf[p + 6] = ly * sy + ty;
        buf[p + 7] = reach * sx;
        buf[p + 8] = thickness <= 0 ? 0 : Math.max(1.0f, thickness * sx);
        color(p + 9, argb);
    }

    /** A soft shadow or glow around the outside of a rounded rectangle. Drawn only on vector surfaces. */
    public static void glow(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, float feather, int argb) {
        if (!surface() || w <= 0 || h <= 0 || feather <= 0 || (argb >>> 24) == 0) return;
        bind(g);
        float l = snapX(x), t = snapY(y);
        float dw = Math.max(1.0f, snapX(x + w) - l), dh = Math.max(1.0f, snapY(y + h) - t);
        int p = reserve(GLOW, 8);
        if (p < 0) return;
        buf[p] = l;
        buf[p + 1] = t;
        buf[p + 2] = dw;
        buf[p + 3] = dh;
        buf[p + 4] = Math.min(radius * sx, Math.min(dw, dh) / 2.0f);
        buf[p + 5] = feather * sx;
        color(p + 6, argb);
    }

    private static final int MAX_HOLES = 48;
    private static final float[] HOLES = new float[MAX_HOLES * 4];
    private static int holeCount;

    /**
     * Until {@link #clearHole()}, filled shapes that fully contain this rectangle leave it transparent so
     * GuiGraphicsExtractor art shows through. Several holes may be active at once.
     */
    public static void hole(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        if (!surface() || holeCount >= MAX_HOLES) return;
        bind(g);
        int q = holeCount * 4;
        HOLES[q] = snapX(x);
        HOLES[q + 1] = snapY(y);
        HOLES[q + 2] = Math.round(w * sx);
        HOLES[q + 3] = Math.round(h * sy);
        holeCount++;
    }

    public static void clearHole() {
        holeCount = 0;
    }

    private static void put(int op, float x, float y, float w, float h, float r0, float r1, float r2, float r3,
                            int top, int bottom) {
        if (holeCount > 0 && op == FILL) {
            int inside = 0;
            for (int i = 0; i < holeCount; i++) {
                int q = i * 4;
                if (HOLES[q] >= x && HOLES[q + 1] >= y
                        && HOLES[q] + HOLES[q + 2] <= x + w && HOLES[q + 1] + HOLES[q + 3] <= y + h) {
                    inside++;
                }
            }
            if (inside > 0) {
                int q = reserve(FILL_HOLE, 10 + 4 * inside);
                if (q < 0) return;
                buf[q] = x;
                buf[q + 1] = y;
                buf[q + 2] = w;
                buf[q + 3] = h;
                buf[q + 4] = r0;
                color(q + 5, top);
                color(q + 7, bottom);
                buf[q + 9] = inside;
                int out = q + 10;
                for (int i = 0; i < holeCount; i++) {
                    int src = i * 4;
                    if (HOLES[src] >= x && HOLES[src + 1] >= y
                            && HOLES[src] + HOLES[src + 2] <= x + w && HOLES[src + 1] + HOLES[src + 3] <= y + h) {
                        System.arraycopy(HOLES, src, buf, out, 4);
                        out += 4;
                    }
                }
                return;
            }
        }
        int p = reserve(op, 12);
        if (p < 0) return;
        buf[p] = x;
        buf[p + 1] = y;
        buf[p + 2] = w;
        buf[p + 3] = h;
        buf[p + 4] = r0;
        buf[p + 5] = r1;
        buf[p + 6] = r2;
        buf[p + 7] = r3;
        color(p + 8, top);
        color(p + 10, bottom);
    }

    // ---- fallbacks so shared widget code works on both renderers ----

    public static void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int argb) {
        if (surface()) fillRect(g, x1, y1, x2, y2, argb); else g.fill(x1, y1, x2, y2, argb);
    }

    public static void fillGradient(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom) {
        if (surface()) fillGradientRect(g, x1, y1, x2, y2, top, bottom); else g.fillGradient(x1, y1, x2, y2, top, bottom);
    }

    public static void scissor(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        if (surface()) scissorPush(g, x1, y1, x2, y2); else g.enableScissor(x1, y1, x2, y2);
    }

    public static void scissorEnd(GuiGraphicsExtractor g) {
        if (surface()) scissorPop(); else g.disableScissor();
    }

    // ---- text ----

    /** 0 regular, 1 medium, 2 semibold. */
    static int slot(Identifier font, boolean bold) {
        String name = font == null ? "ui" : font.getPath();
        int variant = name.indexOf("_x");
        if (variant > 0) name = name.substring(0, variant);
        int slot = switch (name) {
            case "medium", "brand", "title" -> 1;
            case "bold", "heading" -> 2;
            default -> 0;
        };
        return bold ? 2 : slot;
    }

    static float em(Identifier font) {
        String name = font == null ? "ui" : font.getPath();
        int variant = name.indexOf("_x");
        if (variant > 0) name = name.substring(0, variant);
        return switch (name) {
            case "heading" -> 26;
            case "brand" -> 28;
            case "title" -> 15;
            case "caption" -> 12;
            case "small" -> 11;
            default -> 13;
        };
    }

    /** Advance width in layout units, or -1 when NanoVG cannot measure. */
    public static int width(Identifier font, boolean bold, String text) {
        if (text == null || text.isEmpty()) return 0;
        float w = NanoVgContext.measure(slot(font, bold), em(font), text);
        return w < 0 ? -1 : (int) Math.ceil(w);
    }

    /** Draws text the way {@code GuiGraphicsExtractor.drawString} places a Vanta TTF line: baseline 7 units below y. */
    public static void text(GuiGraphicsExtractor g, Identifier font, boolean bold, String text, int x, int y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) == 0) return;
        bind(g);
        int p = reserve(TEXT, 6);
        if (p < 0) return;
        buf[p] = snapX(x);
        buf[p + 1] = snapY(y + 7);
        buf[p + 2] = em(font) * sy;
        buf[p + 3] = slot(font, bold);
        color(p + 4, argb);
        strings.add(text);
    }

    /** Text at an arbitrary size: {@code centerY} is the cap-centre line, the same placement VantaText uses. */
    public static void textSized(GuiGraphicsExtractor g, int fontSlot, float size, String text, float x, float centerY,
                                 int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) == 0) return;
        bind(g);
        int p = reserve(TEXT, 6);
        if (p < 0) return;
        buf[p] = Math.round(x * sx + tx);
        buf[p + 1] = Math.round((centerY + 0.385f * size) * sy + ty);
        buf[p + 2] = size * sy;
        buf[p + 3] = fontSlot;
        color(p + 4, argb);
        strings.add(text);
    }

    private record WidthKey(int slot, float size, String text) {}

    // Measuring goes through NanoVG on every call, and menus measure the same labels every frame.
    private static final java.util.Map<WidthKey, Integer> WIDTHS = new java.util.HashMap<>();

    public static int widthSized(int fontSlot, float size, String text) {
        if (text == null || text.isEmpty()) return 0;
        WidthKey key = new WidthKey(fontSlot, size, text);
        Integer cached = WIDTHS.get(key);
        if (cached != null) return cached;
        float w = NanoVgContext.measure(fontSlot, size, text);
        if (w < 0) return -1;
        int rounded = Math.round(w);
        if (WIDTHS.size() > 4096) WIDTHS.clear();
        WIDTHS.put(key, rounded);
        return rounded;
    }

    // ---- clipping ----

    public static void scissorPush(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        bind(g);
        int p = reserve(SCISSOR_PUSH, 4);
        if (p < 0) return;
        float l = snapX(x1), t = snapY(y1);
        buf[p] = l;
        buf[p + 1] = t;
        buf[p + 2] = Math.max(0, snapX(x2) - l);
        buf[p + 3] = Math.max(0, snapY(y2) - t);
    }

    public static void scissorPop() {
        reserve(SCISSOR_POP, 0);
    }

    // ---- images ----

    /** Draws a classpath PNG (for example "/assets/dropperutils/textures/gui/logo.png"). */
    public static void image(GuiGraphicsExtractor g, String resource, int x, int y, int w, int h, float alpha) {
        bind(g);
        int p = reserve(IMAGE, 5);
        if (p < 0) return;
        buf[p] = snapX(x);
        buf[p + 1] = snapY(y);
        buf[p + 2] = Math.round(w * sx);
        buf[p + 3] = Math.round(h * sy);
        buf[p + 4] = alpha;
        strings.add(resource);
    }

    private record FallbackImage(Identifier id, int width, int height) {}
    private static final java.util.Map<String, FallbackImage> FALLBACK_IMAGES = new java.util.HashMap<>();

    private static FallbackImage fallbackImage(String key, byte[] png) {
        String cacheKey = key + ":" + Arrays.hashCode(png);
        FallbackImage cached = FALLBACK_IMAGES.get(cacheKey);
        if (cached != null) return cached;
        try {
            NativeImage decoded = NativeImage.read(new ByteArrayInputStream(png));
            int width = decoded.getWidth(), height = decoded.getHeight();
            if (width <= 0 || height <= 0 || width > 2048 || height > 2048) {
                decoded.close();
                return null;
            }
            Identifier id = Identifier.fromNamespaceAndPath("vanta-nvg",
                    "fallback/" + Integer.toUnsignedString(key.hashCode(), 16) + "_"
                            + Integer.toUnsignedString(Arrays.hashCode(png), 16));
            Minecraft.getInstance().getTextureManager().registerProvider(id, new net.minecraft.client.renderer.texture.ExternalTextureProvider(
                    net.minecraft.client.renderer.texture.TextureResources.from2dImage(() -> "Vanta vector fallback " + key, decoded)));
            FallbackImage result = new FallbackImage(id, width, height);
            FALLBACK_IMAGES.put(cacheKey, result);
            return result;
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }

    private static final java.util.Map<String, byte[]> ENCODED = new java.util.HashMap<>();
    private static final java.util.Map<String, Boolean> RESOURCES = new java.util.HashMap<>();

    static byte[] encoded(String key) {
        return ENCODED.get(key);
    }

    /** Draws an in-memory PNG (for example a mod's jar icon); the image is uploaded to NanoVG once per key. */
    public static void imagePng(GuiGraphicsExtractor g, String key, byte[] png, int x, int y, int w, int h) {
        if (png == null || png.length == 0 || w <= 0 || h <= 0) return;
        if (!surface()) {
            FallbackImage texture = fallbackImage(key, png);
            if (texture != null) {
                g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, texture.id(), x, y, 0.0f, 0.0f, w, h,
                        texture.width(), texture.height(), texture.width(), texture.height());
            }
            return;
        }
        String memoryKey = "mem:" + key;
        ENCODED.putIfAbsent(memoryKey, png);
        image(g, memoryKey, x, y, w, h, 1.0f);
    }

    /** Draws a mod-bundled texture identifier through NanoVG; false if it is not a classpath PNG. */
    public static boolean texture(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, float alpha) {
        if (!surface()) return false;
        String path = "/assets/" + id.getNamespace() + "/" + id.getPath();
        boolean present = RESOURCES.computeIfAbsent(path, k -> Vg.class.getResource(k) != null);
        if (!present) return false;
        image(g, path, x, y, w, h, alpha);
        return true;
    }

    // ---- icon primitives (logical float coordinates, no snapping so strokes stay centred) ----

    public static void line(GuiGraphicsExtractor g, float x1, float y1, float x2, float y2, float thickness, int argb) {
        bind(g);
        int p = reserve(LINE, 7);
        if (p < 0) return;
        buf[p] = x1 * sx + tx;
        buf[p + 1] = y1 * sy + ty;
        buf[p + 2] = x2 * sx + tx;
        buf[p + 3] = y2 * sy + ty;
        buf[p + 4] = thickness * sx;
        color(p + 5, argb);
    }

    public static void disc(GuiGraphicsExtractor g, float cx, float cy, float radius, int argb) {
        bind(g);
        int p = reserve(DISC, 5);
        if (p < 0) return;
        buf[p] = cx * sx + tx;
        buf[p + 1] = cy * sy + ty;
        buf[p + 2] = radius * sx;
        color(p + 3, argb);
    }

    public static void arc(GuiGraphicsExtractor g, float cx, float cy, float radius, float fromDegrees, float toDegrees,
                           float thickness, int argb) {
        bind(g);
        int p = reserve(ARC, 8);
        if (p < 0) return;
        buf[p] = cx * sx + tx;
        buf[p + 1] = cy * sy + ty;
        buf[p + 2] = radius * sx;
        buf[p + 3] = (float) Math.toRadians(fromDegrees);
        buf[p + 4] = (float) Math.toRadians(toDegrees);
        buf[p + 5] = thickness * sx;
        color(p + 6, argb);
    }

    public static void polygon(GuiGraphicsExtractor g, float[] points, boolean fill, float thickness, int argb) {
        bind(g);
        int n = points.length / 2;
        int p = reserve(POLY, 5 + points.length);
        if (p < 0) return;
        buf[p] = n;
        buf[p + 1] = fill ? 1 : 0;
        buf[p + 2] = thickness * sx;
        color(p + 3, argb);
        for (int i = 0; i < n; i++) {
            buf[p + 5 + i * 2] = points[i * 2] * sx + tx;
            buf[p + 6 + i * 2] = points[i * 2 + 1] * sy + ty;
        }
    }
}
