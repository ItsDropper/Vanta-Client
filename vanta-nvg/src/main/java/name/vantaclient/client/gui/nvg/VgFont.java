package name.vantaclient.client.gui.nvg;

import org.lwjgl.stb.STBTTFontinfo;
import org.lwjgl.stb.STBTruetype;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Glyph atlas and text layout that reproduces NanoVG's (fontstash's) placement with stb_truetype so the
 * Blaze3D renderer sets text exactly where the OpenGL NanoVG renderer does: sizes quantized to tenths of
 * a pixel, font scale {@code size / (ascent - descent)}, integer-rounded advances, floored glyph origins
 * and one pixel of atlas padding.
 */
final class VgFont {
    static final int ATLAS = 2048;
    private static final String[] FILES = {"geist_regular.ttf", "geist_medium.ttf", "geist_semibold.ttf"};

    /** Receives one positioned glyph: pixel rectangle plus atlas texel rectangle. */
    interface GlyphSink {
        void glyph(float x0, float y0, float x1, float y1, int u0, int v0, int u1, int v1);
    }

    private record Glyph(int ax, int ay, int w, int h, int xoff, int yoff) {}

    private final STBTTFontinfo[] infos = new STBTTFontinfo[FILES.length];
    private final ByteBuffer[] data = new ByteBuffer[FILES.length];
    private final int[] heights = new int[FILES.length];
    private final Map<Long, Glyph> glyphs = new HashMap<>();
    private final ByteBuffer atlas = MemoryUtil.memCalloc(ATLAS * ATLAS);
    private int penX, penY, rowHeight;
    private boolean full;
    private int dirtyMin = Integer.MAX_VALUE, dirtyMax = -1;

    VgFont() {
        for (int i = 0; i < FILES.length; i++) {
            try (InputStream in = VgFont.class.getResourceAsStream("/assets/vanta/font/" + FILES[i])) {
                if (in == null) throw new IOException("missing font " + FILES[i]);
                byte[] bytes = in.readAllBytes();
                data[i] = MemoryUtil.memAlloc(bytes.length);
                data[i].put(bytes).flip();
                infos[i] = STBTTFontinfo.calloc();
                if (!STBTruetype.stbtt_InitFont(infos[i], data[i])) throw new IOException("stb rejected " + FILES[i]);
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    IntBuffer ascent = stack.mallocInt(1), descent = stack.mallocInt(1), gap = stack.mallocInt(1);
                    STBTruetype.stbtt_GetFontVMetrics(infos[i], ascent, descent, gap);
                    heights[i] = Math.max(1, ascent.get(0) - descent.get(0));
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static int quantize(float size) {
        return (int) (size * 10.0f);
    }

    private float scale(int slot, int size10) {
        return (size10 / 10.0f) / heights[slot];
    }

    /** Advance of {@code text} in pixels, identical to NanoVG's text bounds advance. */
    float measure(int slot, float size, String text) {
        return layout(slot, size, text, 0.0f, 0.0f, null);
    }

    /**
     * Lays out {@code text} from the baseline origin and reports each glyph to {@code sink} (may be null).
     * Returns the total advance.
     */
    float layout(int slot, float size, String text, float x, float baseline, GlyphSink sink) {
        int size10 = quantize(size);
        if (size10 < 20) return 0.0f;
        STBTTFontinfo info = infos[slot];
        float scale = scale(slot, size10);
        float pen = x;
        int prev = -1;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            int glyphIndex = STBTruetype.stbtt_FindGlyphIndex(info, cp);
            if (prev != -1) {
                float kern = STBTruetype.stbtt_GetGlyphKernAdvance(info, prev, glyphIndex) * scale;
                pen += (int) (kern + 0.5f);
            }
            if (sink != null) {
                Glyph g = glyph(slot, size10, glyphIndex, scale);
                if (g != null && g.w > 0 && g.h > 0) {
                    float rx = (float) Math.floor(pen + g.xoff);
                    float ry = (float) Math.floor(baseline + g.yoff);
                    sink.glyph(rx, ry, rx + g.w, ry + g.h, g.ax, g.ay, g.ax + g.w, g.ay + g.h);
                }
            }
            int xadv10 = (int) (advance(info, glyphIndex) * scale * 10.0f);
            pen += (int) (xadv10 / 10.0f + 0.5f);
            prev = glyphIndex;
        }
        return pen - x;
    }

    private static int advance(STBTTFontinfo info, int glyph) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer adv = stack.mallocInt(1), lsb = stack.mallocInt(1);
            STBTruetype.stbtt_GetGlyphHMetrics(info, glyph, adv, lsb);
            return adv.get(0);
        }
    }

    private Glyph glyph(int slot, int size10, int glyphIndex, float scale) {
        long key = ((long) slot << 56) ^ ((long) size10 << 32) ^ glyphIndex;
        Glyph cached = glyphs.get(key);
        if (cached != null) return cached;
        if (full) return null;
        STBTTFontinfo info = infos[slot];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer x0 = stack.mallocInt(1), y0 = stack.mallocInt(1), x1 = stack.mallocInt(1), y1 = stack.mallocInt(1);
            STBTruetype.stbtt_GetGlyphBitmapBox(info, glyphIndex, scale, scale, x0, y0, x1, y1);
            int w = x1.get(0) - x0.get(0), h = y1.get(0) - y0.get(0);
            Glyph glyph;
            if (w <= 0 || h <= 0) {
                glyph = new Glyph(0, 0, 0, 0, x0.get(0), y0.get(0));
            } else {
                int cw = w + 2, ch = h + 2;
                if (penX + cw > ATLAS) {
                    penX = 0;
                    penY += rowHeight;
                    rowHeight = 0;
                }
                if (penY + ch > ATLAS || cw > ATLAS) {
                    full = true;
                    return null;
                }
                int ax = penX + 1, ay = penY + 1;
                STBTruetype.stbtt_MakeGlyphBitmap(info, atlas.slice(ay * ATLAS + ax, atlas.capacity() - (ay * ATLAS + ax)),
                        w, h, ATLAS, scale, scale, glyphIndex);
                penX += cw;
                rowHeight = Math.max(rowHeight, ch);
                dirtyMin = Math.min(dirtyMin, penY);
                dirtyMax = Math.max(dirtyMax, penY + ch - 1);
                glyph = new Glyph(ax, ay, w, h, x0.get(0), y0.get(0));
            }
            glyphs.put(key, glyph);
            return glyph;
        }
    }

    /** True when the atlas ran out of space; the owner should {@link #reset()} between frames. */
    boolean isFull() {
        return full;
    }

    void reset() {
        glyphs.clear();
        MemoryUtil.memSet(atlas, 0);
        penX = penY = rowHeight = 0;
        full = false;
        dirtyMin = 0;
        dirtyMax = ATLAS - 1;
    }

    /** Rows needing upload as {first, last}, or null; clears the dirty range. */
    int[] takeDirtyRows() {
        if (dirtyMax < dirtyMin) return null;
        int[] rows = {dirtyMin, Math.min(dirtyMax, ATLAS - 1)};
        dirtyMin = Integer.MAX_VALUE;
        dirtyMax = -1;
        return rows;
    }

    /** Atlas bytes for rows {@code first..last}, as a standalone buffer positioned at zero. */
    ByteBuffer rows(int first, int last) {
        return atlas.slice(first * ATLAS, (last - first + 1) * ATLAS);
    }
}
