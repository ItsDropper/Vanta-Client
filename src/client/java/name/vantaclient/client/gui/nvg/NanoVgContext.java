package name.vantaclient.client.gui.nvg;

import net.minecraft.client.Minecraft;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.nanovg.NanoVGGL3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Minimal NanoVG host for Vanta's vector-rendered menu experiment. Minecraft defers GuiGraphics work
 * until the end of the frame, so vector drawing is queued during Screen.render and replayed once the
 * normal GUI pass has finished, into whatever framebuffer Minecraft last drew to.
 */
public final class NanoVgContext {
    public static final String REGULAR = "poppins-regular";
    public static final String MEDIUM = "poppins-medium";
    public static final String BOLD = "poppins-semibold";

    private static final List<Consumer<NanoVgContext>> QUEUE = new ArrayList<>();
    private static NanoVgContext instance;
    private static boolean failed;
    private static int diagnostics;

    private final long handle;
    private final NVGColor colorA = NVGColor.calloc();
    private final NVGColor colorB = NVGColor.calloc();
    private final List<ByteBuffer> fontData = new ArrayList<>();
    /** Device pixels per drawing unit for the frame being drawn. */
    private float unit = 1.0f;

    private NanoVgContext(long handle) {
        this.handle = handle;
        loadFont(REGULAR, "poppins_regular.ttf");
        loadFont(MEDIUM, "poppins_medium.ttf");
        loadFont(BOLD, "poppins_semibold.ttf");
    }

    private void loadFont(String name, String file) {
        try (InputStream in = NanoVgContext.class.getResourceAsStream("/assets/vanta/font/" + file)) {
            if (in == null) throw new IOException("missing font " + file);
            byte[] bytes = in.readAllBytes();
            ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length);
            buffer.put(bytes).flip();
            fontData.add(buffer);
            if (NanoVG.nvgCreateFontMem(handle, name, buffer, false) < 0) {
                throw new IOException("NanoVG rejected font " + file);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Queues drawing for this frame; it runs after Minecraft's GUI pass. */
    public static void queue(Consumer<NanoVgContext> drawing) {
        if (!failed) QUEUE.add(drawing);
    }

    /** Called from the end of GameRenderer.render. */
    public static void flush() {
        if (QUEUE.isEmpty()) return;
        List<Consumer<NanoVgContext>> work = new ArrayList<>(QUEUE);
        QUEUE.clear();
        if (failed) return;
        try {
            if (instance == null) {
                long handle = NanoVGGL3.nvgCreate(NanoVGGL3.NVG_ANTIALIAS);
                if (handle == 0L) throw new IllegalStateException("nvgCreate failed");
                instance = new NanoVgContext(handle);
            }
            instance.run(work);
        } catch (Throwable t) {
            failed = true;
            System.err.println("[Vanta] NanoVG disabled: " + t);
            t.printStackTrace();
        }
    }

    private void run(List<Consumer<NanoVgContext>> work) {
        var window = Minecraft.getInstance().getWindow();
        int width = window.getWidth();
        int height = window.getHeight();
        if (width <= 0 || height <= 0) return;
        unit = height / 720.0f;

        int program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
        int vao = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
        int arrayBuffer = GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING);
        int activeTexture = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
        int[] viewport = new int[4];
        GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, viewport);
        boolean blend = GL11C.glIsEnabled(GL11C.GL_BLEND);
        boolean depth = GL11C.glIsEnabled(GL11C.GL_DEPTH_TEST);
        boolean cull = GL11C.glIsEnabled(GL11C.GL_CULL_FACE);
        boolean scissor = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST);
        boolean stencil = GL11C.glIsEnabled(GL11C.GL_STENCIL_TEST);
        int srcRgb = GL11C.glGetInteger(GL20C.GL_BLEND_SRC_RGB);
        int dstRgb = GL11C.glGetInteger(GL20C.GL_BLEND_DST_RGB);
        int srcAlpha = GL11C.glGetInteger(GL20C.GL_BLEND_SRC_ALPHA);
        int dstAlpha = GL11C.glGetInteger(GL20C.GL_BLEND_DST_ALPHA);
        int unpackAlignment = GL11C.glGetInteger(GL11C.GL_UNPACK_ALIGNMENT);
        int unpackRowLength = GL11C.glGetInteger(GL11C.GL_UNPACK_ROW_LENGTH);
        int unpackSkipPixels = GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_PIXELS);
        int unpackSkipRows = GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_ROWS);

        if (diagnostics++ < 3) {
            int fbo = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
            int attached = fbo == 0 ? 0 : GL30C.glGetFramebufferAttachmentParameteri(GL30C.GL_DRAW_FRAMEBUFFER,
                    GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
            System.out.println("[Vanta] NanoVG frame " + width + "x" + height + " drawFbo=" + fbo
                    + " colorTexture=" + attached + " viewport=" + viewport[2] + "x" + viewport[3]
                    + " commands=" + work.size());
        }
        // Minecraft keeps a sampler object bound on unit 0; it would override NanoVG's texture parameters and
        // make its mip-less font atlas incomplete, which samples as transparent.
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
        int texture = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
        int sampler = GL11C.glGetInteger(org.lwjgl.opengl.GL33C.GL_SAMPLER_BINDING);
        org.lwjgl.opengl.GL33C.glBindSampler(0, 0);
        int drawFbo = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean redirected = bindMainTarget();
        GL11C.glViewport(0, 0, width, height);
        NanoVG.nvgBeginFrame(handle, width, height, 1.0f);
        for (Consumer<NanoVgContext> drawing : work) drawing.accept(this);
        NanoVG.nvgEndFrame(handle);
        if (diagnostics <= 3) System.out.println("[Vanta] NanoVG glError=" + GL11C.glGetError());

        org.lwjgl.opengl.GL33C.glBindSampler(0, sampler);
        if (redirected) GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, drawFbo);
        GL20C.glUseProgram(program);
        GL30C.glBindVertexArray(vao);
        GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, arrayBuffer);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
        GL13C.glActiveTexture(activeTexture);
        GL11C.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        set(GL11C.GL_BLEND, blend);
        set(GL11C.GL_DEPTH_TEST, depth);
        set(GL11C.GL_CULL_FACE, cull);
        set(GL11C.GL_SCISSOR_TEST, scissor);
        set(GL11C.GL_STENCIL_TEST, stencil);
        GL14Blend.restore(srcRgb, dstRgb, srcAlpha, dstAlpha);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, unpackAlignment);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, unpackRowLength);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, unpackSkipPixels);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, unpackSkipRows);
    }

    private int targetFbo;

    /** Points the draw framebuffer at Minecraft's main colour texture so vector output is part of the frame. */
    private boolean bindMainTarget() {
        var colorTexture = Minecraft.getInstance().getMainRenderTarget().getColorTexture();
        if (!(colorTexture instanceof com.mojang.blaze3d.opengl.GlTexture gl)) return false;
        if (targetFbo == 0) targetFbo = GL30C.glGenFramebuffers();
        GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, targetFbo);
        GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D,
                gl.glId(), 0);
        if (GL30C.glCheckFramebufferStatus(GL30C.GL_DRAW_FRAMEBUFFER) != GL30C.GL_FRAMEBUFFER_COMPLETE) {
            System.out.println("[Vanta] NanoVG target framebuffer incomplete");
            return false;
        }
        return true;
    }

    private static void set(int capability, boolean enabled) {
        if (enabled) GL11C.glEnable(capability); else GL11C.glDisable(capability);
    }

    private static final class GL14Blend {
        static void restore(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
            org.lwjgl.opengl.GL14C.glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
        }
    }

    // ---- drawing helpers; all coordinates are in 720p-relative units ----

    public float unit() {
        return unit;
    }

    public int viewWidth() {
        return Math.round(Minecraft.getInstance().getWindow().getWidth() / unit);
    }

    public int viewHeight() {
        return Math.round(Minecraft.getInstance().getWindow().getHeight() / unit);
    }

    private NVGColor color(NVGColor target, int argb) {
        return NanoVG.nvgRGBA((byte) (argb >> 16), (byte) (argb >> 8), (byte) argb, (byte) (argb >>> 24), target);
    }

    public void roundRect(float x, float y, float w, float h, float radius, int argb) {
        NanoVG.nvgBeginPath(handle);
        NanoVG.nvgRoundedRect(handle, x * unit, y * unit, w * unit, h * unit, radius * unit);
        NanoVG.nvgFillColor(handle, color(colorA, argb));
        NanoVG.nvgFill(handle);
    }

    public void outline(float x, float y, float w, float h, float radius, float width, int argb) {
        float half = width * unit / 2.0f;
        NanoVG.nvgBeginPath(handle);
        NanoVG.nvgRoundedRect(handle, x * unit + half, y * unit + half, w * unit - half * 2,
                h * unit - half * 2, Math.max(0.0f, radius * unit - half));
        NanoVG.nvgStrokeColor(handle, color(colorA, argb));
        NanoVG.nvgStrokeWidth(handle, width * unit);
        NanoVG.nvgStroke(handle);
    }

    public void gradientRoundRect(float x, float y, float w, float h, float radius, int top, int bottom) {
        var paint = org.lwjgl.nanovg.NVGPaint.calloc();
        try {
            NanoVG.nvgLinearGradient(handle, 0, y * unit, 0, (y + h) * unit, color(colorA, top), color(colorB, bottom), paint);
            NanoVG.nvgBeginPath(handle);
            NanoVG.nvgRoundedRect(handle, x * unit, y * unit, w * unit, h * unit, radius * unit);
            NanoVG.nvgFillPaint(handle, paint);
            NanoVG.nvgFill(handle);
        } finally {
            paint.free();
        }
    }

    public void shadow(float x, float y, float w, float h, float radius, float blur, int argb) {
        var paint = org.lwjgl.nanovg.NVGPaint.calloc();
        try {
            NanoVG.nvgBoxGradient(handle, x * unit, (y + 2) * unit, w * unit, h * unit, radius * unit, blur * unit,
                    color(colorA, argb), color(colorB, argb & 0x00FFFFFF), paint);
            NanoVG.nvgBeginPath(handle);
            NanoVG.nvgRect(handle, (x - blur * 2) * unit, (y - blur) * unit, (w + blur * 4) * unit, (h + blur * 4) * unit);
            NanoVG.nvgFillPaint(handle, paint);
            NanoVG.nvgFill(handle);
        } finally {
            paint.free();
        }
    }

    public void disc(float cx, float cy, float radius, int argb) {
        NanoVG.nvgBeginPath(handle);
        NanoVG.nvgCircle(handle, cx * unit, cy * unit, radius * unit);
        NanoVG.nvgFillColor(handle, color(colorA, argb));
        NanoVG.nvgFill(handle);
    }

    /** Draws text with its vertical centre at {@code centerY}. */
    public void text(String value, float x, float centerY, float size, String font, int argb) {
        NanoVG.nvgFontFace(handle, font);
        NanoVG.nvgFontSize(handle, size * unit);
        NanoVG.nvgTextAlign(handle, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        NanoVG.nvgFillColor(handle, color(colorA, argb));
        NanoVG.nvgText(handle, x * unit, centerY * unit, value);
    }

    public void textCentered(String value, float centerX, float centerY, float size, String font, int argb) {
        NanoVG.nvgFontFace(handle, font);
        NanoVG.nvgFontSize(handle, size * unit);
        NanoVG.nvgTextAlign(handle, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        NanoVG.nvgFillColor(handle, color(colorA, argb));
        NanoVG.nvgText(handle, centerX * unit, centerY * unit, value);
    }
}
