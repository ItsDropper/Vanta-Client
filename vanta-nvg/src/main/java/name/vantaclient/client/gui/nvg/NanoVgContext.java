package name.vantaclient.client.gui.nvg;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.nanovg.NanoVGGL3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * NanoVG host for Vanta's vector-rendered menu. Minecraft defers GuiGraphicsExtractor work until the end of the
 * frame, so vector drawing is recorded during Screen.render ({@link Vg} command buffer plus ad-hoc
 * lambdas) and replayed once the normal GUI pass has finished, into Minecraft's main render target.
 */
public final class NanoVgContext implements VgBackend {
    public static final String REGULAR = "poppins-regular";
    public static final String MEDIUM = "poppins-medium";
    public static final String BOLD = "poppins-semibold";
    static final String[] FONT_NAMES = {REGULAR, MEDIUM, BOLD};

    private static final List<Consumer<NanoVgContext>> QUEUE = new ArrayList<>();
    private static NanoVgContext instance;
    private static boolean failed;
    private static boolean initAttempted;

    private final long handle;
    private final GuiGraphicsExtractor fallbackGraphics;
    private final NVGColor colorA;
    private final NVGColor colorB;
    private final NVGPaint paint;
    private final List<ByteBuffer> fontData = new ArrayList<>();
    private final Map<String, Integer> images = new HashMap<>();
    private final Map<Long, Float> widths = new HashMap<>();
    /** Device pixels per drawing unit for the frame being drawn. */
    private float unit = 1.0f;
    private int targetFbo;
    private int stencilBuffer;
    private int stencilWidth;
    private int stencilHeight;

    private NanoVgContext(long handle) {
        this.handle = handle;
        this.fallbackGraphics = null;
        this.colorA = NVGColor.calloc();
        this.colorB = NVGColor.calloc();
        this.paint = NVGPaint.calloc();
        loadFont(REGULAR, "geist_regular.ttf");
        loadFont(MEDIUM, "geist_medium.ttf");
        loadFont(BOLD, "geist_semibold.ttf");
    }

    /** A lightweight drawing facade for Minecraft's active GUI renderer. */
    private NanoVgContext(GuiGraphicsExtractor graphics) {
        this.handle = 0L;
        this.fallbackGraphics = graphics;
        this.colorA = null;
        this.colorB = null;
        this.paint = null;
        this.unit = NanoVgGuiFallback.unit();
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

    /** True when NanoVG could be created on this machine; creates it on first use. */
    public static boolean available() {
        if (useBlaze()) return VgGpu.available();
        // Check the active target even after initialization so a backend change cannot leave
        // NanoVGGL3 drawing against a stale OpenGL assumption.
        if (instance != null) return true;
        if (initAttempted) return false;
        initAttempted = true;
        GlState saved = GlState.capture();
        try {
            long handle = NanoVGGL3.nvgCreate(NanoVGGL3.NVG_ANTIALIAS);
            if (handle == 0L) throw new IllegalStateException("nvgCreate failed");
            instance = new NanoVgContext(handle);
            return true;
        } catch (Throwable t) {
            fail(t);
            return false;
        } finally {
            saved.restore();
        }
    }

    private static final boolean FORCE_BLAZE = Boolean.getBoolean("vanta.nvg.blaze");
    private static boolean forceBlaze = FORCE_BLAZE;

    /** Forces the Blaze3D renderer even on OpenGL (used to compare both renderers on one backend). */
    public static void setForceBlaze(boolean force) {
        forceBlaze = force || FORCE_BLAZE;
    }

    /**
     * The Blaze3D renderer draws whenever the active backend is not OpenGL (Vulkan, for example), when
     * NanoVG's OpenGL path failed, or when forced; NanoVG itself needs a GL context.
     */
    static boolean useBlaze() {
        return forceBlaze || failed
                || glTextureId(Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture()) < 0;
    }

    /**
     * The OpenGL name of a texture, or -1 on other backends. Minecraft's GlTexture class is package-private
     * from 26.4, so it is matched by name and read reflectively.
     */
    private static int glTextureId(Object texture) {
        if (texture == null
                || !texture.getClass().getName().equals("com.mojang.renderpearl.backend.opengl.GlTexture")) {
            return -1;
        }
        try {
            var glId = texture.getClass().getDeclaredMethod("glId");
            glId.setAccessible(true);
            return (int) glId.invoke(texture);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return -1;
        }
    }

    private static void fail(Throwable t) {
        failed = true;
        System.err.println("[Vanta] NanoVG disabled, using GuiGraphicsExtractor: " + t);
        t.printStackTrace();
    }

    /** Queues drawing for this frame; it runs after Minecraft's GUI pass. */
    public static void queue(Consumer<NanoVgContext> drawing) {
        if (drawing != null) QUEUE.add(drawing);
    }

    /** Advance of {@code text} in em-size units; cached. Returns -1 when NanoVG is unavailable. */
    static float measure(int fontSlot, float size, String text) {
        if (useBlaze()) return VgGpu.measure(fontSlot, size, text);
        if (!available()) return -1.0f;
        NanoVgContext c = instance;
        long key = ((long) text.hashCode() << 32) ^ ((long) fontSlot << 24) ^ Float.floatToIntBits(size);
        Float cached = c.widths.get(key);
        if (cached != null) return cached;
        NanoVG.nvgFontFace(c.handle, FONT_NAMES[fontSlot]);
        NanoVG.nvgFontSize(c.handle, size);
        float width = NanoVG.nvgTextBounds(c.handle, 0, 0, text, (java.nio.FloatBuffer) null);
        if (c.widths.size() > 8192) c.widths.clear();
        c.widths.put(key, width);
        return width;
    }

    /**
     * Called at the end of Screen.render when NanoVGGL3 is unavailable. Drawing is submitted
     * through GuiGraphicsExtractor, which delegates to Minecraft's active render backend.
     */
    public static void flush(GuiGraphicsExtractor graphics) {
        if (QUEUE.isEmpty() && !Vg.hasCommands()) return;
        if (available()) return;
        List<Consumer<NanoVgContext>> work = new ArrayList<>(QUEUE);
        QUEUE.clear();
        try {
            if (graphics != null) {
                NanoVgContext fallback = new NanoVgContext(graphics);
                for (Consumer<NanoVgContext> drawing : work) drawing.accept(fallback);
            }
        } catch (Throwable t) {
            System.err.println("[Vanta] GUI vector fallback failed: " + t);
            t.printStackTrace();
        } finally {
            Vg.discard();
        }
    }

    /** Called just before Minecraft draws its GUI, so these shapes lie beneath it. */
    public static void flushUnderlay() {
        Vg.swap();
        try {
            if (!Vg.hasCommands()) return;
            if (useBlaze()) {
                try {
                    if (VgGpu.available()) VgGpu.render();
                } catch (Throwable t) {
                    VgGpu.fail(t);
                }
            } else if (!failed && available()) {
                try {
                    instance.run(List.of());
                } catch (Throwable t) {
                    fail(t);
                }
            }
        } finally {
            Vg.discard();
            Vg.swap();
        }
    }

    /** Called from the end of GameRenderer.render on the OpenGL path. */
    public static void flush() {
        boolean hasBuffer = Vg.hasCommands();
        if (QUEUE.isEmpty() && !hasBuffer) return;
        List<Consumer<NanoVgContext>> work = new ArrayList<>(QUEUE);
        QUEUE.clear();
        if (useBlaze()) {
            // Ad-hoc NanoVG lambdas need the GL context; only the recorded Vg buffer runs here.
            try {
                if (VgGpu.available()) VgGpu.render();
            } catch (Throwable t) {
                VgGpu.fail(t);
            } finally {
                Vg.discard();
            }
            return;
        }
        if (failed || !available()) {
            Vg.discard();
            return;
        }
        try {
            instance.run(work);
        } catch (Throwable t) {
            fail(t);
        } finally {
            Vg.discard();
        }
    }

    private void run(List<Consumer<NanoVgContext>> work) {
        var window = Minecraft.getInstance().getWindow();
        int width = window.getWidth();
        int height = window.getHeight();
        if (width <= 0 || height <= 0) return;
        unit = height / 720.0f;

        GlState saved = GlState.capture();
        boolean redirected = false;
        try {
            redirected = bindMainTarget();
            // Never render NanoVG into whichever framebuffer happened to be bound if the
            // Minecraft target could not be attached.
            if (!redirected) return;
            GL11C.glViewport(0, 0, width, height);
            NanoVG.nvgBeginFrame(handle, width, height, 1.0f);
            Vg.replay(this);
            for (Consumer<NanoVgContext> drawing : work) drawing.accept(this);
            NanoVG.nvgEndFrame(handle);
        } finally {
            if (redirected) GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, saved.drawFbo);
            saved.restore();
        }
    }

    /** Points the draw framebuffer at Minecraft's main colour texture so vector output is part of the frame. */
    private boolean bindMainTarget() {
        var colorTexture = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
        int glTexture = glTextureId(colorTexture);
        if (glTexture < 0) return false;
        if (targetFbo == 0) targetFbo = GL30C.glGenFramebuffers();
        GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, targetFbo);
        GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D,
                glTexture, 0);
        // NanoVG fills concave paths (shapes with holes) through the stencil buffer, which Minecraft's
        // render target does not have, so give our framebuffer a private one.
        var window = Minecraft.getInstance().getWindow();
        int width = window.getWidth(), height = window.getHeight();
        if (stencilBuffer == 0) stencilBuffer = GL30C.glGenRenderbuffers();
        boolean resized = stencilWidth != width || stencilHeight != height;
        if (resized) {
            GL30C.glBindRenderbuffer(GL30C.GL_RENDERBUFFER, stencilBuffer);
            GL30C.glRenderbufferStorage(GL30C.GL_RENDERBUFFER, GL30C.GL_STENCIL_INDEX8, width, height);
            stencilWidth = width;
            stencilHeight = height;
        }
        GL30C.glFramebufferRenderbuffer(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_STENCIL_ATTACHMENT,
                GL30C.GL_RENDERBUFFER, stencilBuffer);
        if (GL30C.glCheckFramebufferStatus(GL30C.GL_DRAW_FRAMEBUFFER) != GL30C.GL_FRAMEBUFFER_COMPLETE) return false;
        if (resized) {
            GL11C.glStencilMask(0xFF);
            GL11C.glClearStencil(0);
            GL11C.glClear(GL11C.GL_STENCIL_BUFFER_BIT);
        }
        return true;
    }

    /** Snapshot of the GL state NanoVG disturbs, so Minecraft's cached state stays valid afterwards. */
    private static final class GlState {
        int program, vao, arrayBuffer, activeTexture, texture, sampler, drawFbo;
        final int[] viewport = new int[4];
        boolean blend, depth, cull, scissor, stencil;
        // NanoVG also moves these. Minecraft assumes they are where it left them, and the underlay pass
        // runs just before the whole GUI is drawn, so a stray one shows up as flickering.
        int uniformBuffer, uniformBase, frontFace, equationRgb, equationAlpha, stencilMask;
        int stencilFunc, stencilRef, stencilValueMask;
        final int[] colorMask = new int[4];
        int srcRgb, dstRgb, srcAlpha, dstAlpha, alignment, rowLength, skipPixels, skipRows;

        static GlState capture() {
            GlState s = new GlState();
            s.program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
            s.vao = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
            s.arrayBuffer = GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING);
            s.activeTexture = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
            // Minecraft keeps a sampler object bound on unit 0; it would override NanoVG's texture
            // parameters and make its mip-less atlases incomplete, which samples as transparent.
            GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
            s.texture = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
            s.sampler = GL11C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
            GL33C.glBindSampler(0, 0);
            s.drawFbo = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
            GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, s.viewport);
            s.blend = GL11C.glIsEnabled(GL11C.GL_BLEND);
            s.depth = GL11C.glIsEnabled(GL11C.GL_DEPTH_TEST);
            s.cull = GL11C.glIsEnabled(GL11C.GL_CULL_FACE);
            s.scissor = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST);
            s.stencil = GL11C.glIsEnabled(GL11C.GL_STENCIL_TEST);
            s.srcRgb = GL11C.glGetInteger(GL20C.GL_BLEND_SRC_RGB);
            s.dstRgb = GL11C.glGetInteger(GL20C.GL_BLEND_DST_RGB);
            s.srcAlpha = GL11C.glGetInteger(GL20C.GL_BLEND_SRC_ALPHA);
            s.dstAlpha = GL11C.glGetInteger(GL20C.GL_BLEND_DST_ALPHA);
            s.uniformBuffer = GL11C.glGetInteger(GL31C.GL_UNIFORM_BUFFER_BINDING);
            s.uniformBase = GL30C.glGetIntegeri(GL31C.GL_UNIFORM_BUFFER_BINDING, 0);
            s.frontFace = GL11C.glGetInteger(GL11C.GL_FRONT_FACE);
            s.equationRgb = GL11C.glGetInteger(GL20C.GL_BLEND_EQUATION_RGB);
            s.equationAlpha = GL11C.glGetInteger(GL20C.GL_BLEND_EQUATION_ALPHA);
            s.stencilMask = GL11C.glGetInteger(GL11C.GL_STENCIL_WRITEMASK);
            s.stencilFunc = GL11C.glGetInteger(GL11C.GL_STENCIL_FUNC);
            s.stencilRef = GL11C.glGetInteger(GL11C.GL_STENCIL_REF);
            s.stencilValueMask = GL11C.glGetInteger(GL11C.GL_STENCIL_VALUE_MASK);
            GL11C.glGetIntegerv(GL11C.GL_COLOR_WRITEMASK, s.colorMask);
            s.alignment = GL11C.glGetInteger(GL11C.GL_UNPACK_ALIGNMENT);
            s.rowLength = GL11C.glGetInteger(GL11C.GL_UNPACK_ROW_LENGTH);
            s.skipPixels = GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_PIXELS);
            s.skipRows = GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_ROWS);
            return s;
        }

        void restore() {
            GL20C.glUseProgram(program);
            GL30C.glBindVertexArray(vao);
            GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, arrayBuffer);
            GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
            GL33C.glBindSampler(0, sampler);
            GL13C.glActiveTexture(activeTexture);
            GL11C.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            set(GL11C.GL_BLEND, blend);
            set(GL11C.GL_DEPTH_TEST, depth);
            set(GL11C.GL_CULL_FACE, cull);
            set(GL11C.GL_SCISSOR_TEST, scissor);
            set(GL11C.GL_STENCIL_TEST, stencil);
            GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, 0, uniformBase);
            GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, uniformBuffer);
            GL11C.glFrontFace(frontFace);
            GL20C.glBlendEquationSeparate(equationRgb, equationAlpha);
            GL11C.glStencilMask(stencilMask);
            GL11C.glStencilFunc(stencilFunc, stencilRef, stencilValueMask);
            GL11C.glColorMask(colorMask[0] != 0, colorMask[1] != 0, colorMask[2] != 0, colorMask[3] != 0);
            GL14C.glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, alignment);
            GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, rowLength);
            GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, skipPixels);
            GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, skipRows);
        }

        private static void set(int capability, boolean enabled) {
            if (enabled) GL11C.glEnable(capability); else GL11C.glDisable(capability);
        }
    }

    // ---- raw device-pixel operations used by the Vg command buffer ----

    NVGColor argb(NVGColor target, int argb) {
        return NanoVG.nvgRGBA((byte) (argb >> 16), (byte) (argb >> 8), (byte) argb, (byte) (argb >>> 24), target);
    }

    private static int unpackColor(float hi, float lo) {
        return ((int) hi << 16) | (int) lo;
    }

    /** Loads a classpath PNG as a NanoVG image once; returns -1 when unavailable. */
    int image(String resource) {
        Integer cached = images.get(resource);
        if (cached != null) return cached;
        int id = -1;
        try (InputStream in = resource.startsWith("mem:") ? null : NanoVgContext.class.getResourceAsStream(resource)) {
            byte[] bytes = resource.startsWith("mem:") ? Vg.encoded(resource) : in == null ? null : in.readAllBytes();
            if (bytes != null) {
                ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length);
                buffer.put(bytes).flip();
                // Game textures on mod tiles are pixel art and must stay sharp when enlarged.
                int flags = resource.startsWith("mem:live/") ? NanoVG.NVG_IMAGE_NEAREST
                        : NanoVG.NVG_IMAGE_GENERATE_MIPMAPS;
                id = NanoVG.nvgCreateImageMem(handle, flags, buffer);
                MemoryUtil.memFree(buffer);
            }
        } catch (IOException ignored) {
        }
        images.put(resource, id);
        return id;
    }

    @Override
    public void execute(int op, float[] a, int p, String text, String resource) {
        switch (op) {
            case Vg.FILL -> {
                float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3];
                int top = unpackColor(a[p + 8], a[p + 9]);
                int bottom = unpackColor(a[p + 10], a[p + 11]);
                NanoVG.nvgBeginPath(handle);
                if (a[p + 4] == a[p + 5] && a[p + 5] == a[p + 6] && a[p + 6] == a[p + 7]) {
                    if (a[p + 4] <= 0.0f) NanoVG.nvgRect(handle, x, y, w, h);
                    else NanoVG.nvgRoundedRect(handle, x, y, w, h, a[p + 4]);
                } else {
                    NanoVG.nvgRoundedRectVarying(handle, x, y, w, h, a[p + 4], a[p + 5], a[p + 6], a[p + 7]);
                }
                if (top == bottom) {
                    NanoVG.nvgFillColor(handle, argb(colorA, top));
                } else {
                    NanoVG.nvgLinearGradient(handle, 0, y, 0, y + h, argb(colorA, top), argb(colorB, bottom), paint);
                    NanoVG.nvgFillPaint(handle, paint);
                }
                NanoVG.nvgFill(handle);
            }
            case Vg.STROKE -> {
                float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3], r = a[p + 4], t = a[p + 5];
                float half = t / 2.0f;
                NanoVG.nvgBeginPath(handle);
                NanoVG.nvgRoundedRect(handle, x + half, y + half, w - t, h - t, Math.max(0.0f, r - half));
                NanoVG.nvgStrokeColor(handle, argb(colorA, unpackColor(a[p + 6], a[p + 7])));
                NanoVG.nvgStrokeWidth(handle, t);
                NanoVG.nvgStroke(handle);
            }
            case Vg.TEXT -> {
                NanoVG.nvgFontFace(handle, FONT_NAMES[(int) a[p + 3]]);
                NanoVG.nvgFontSize(handle, a[p + 2]);
                NanoVG.nvgTextAlign(handle, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_BASELINE);
                NanoVG.nvgFillColor(handle, argb(colorA, unpackColor(a[p + 4], a[p + 5])));
                NanoVG.nvgText(handle, a[p], a[p + 1], text);
            }
            case Vg.FILL_HOLE -> {
                float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3], r = a[p + 4];
                int top = unpackColor(a[p + 5], a[p + 6]);
                int bottom = unpackColor(a[p + 7], a[p + 8]);
                NanoVG.nvgBeginPath(handle);
                if (r <= 0.0f) NanoVG.nvgRect(handle, x, y, w, h); else NanoVG.nvgRoundedRect(handle, x, y, w, h, r);
                int holes = (int) a[p + 9];
                for (int i = 0; i < holes; i++) {
                    int q = p + 10 + i * 4;
                    NanoVG.nvgRect(handle, a[q], a[q + 1], a[q + 2], a[q + 3]);
                    NanoVG.nvgPathWinding(handle, NanoVG.NVG_HOLE);
                }
                if (top == bottom) {
                    NanoVG.nvgFillColor(handle, argb(colorA, top));
                } else {
                    NanoVG.nvgLinearGradient(handle, 0, y, 0, y + h, argb(colorA, top), argb(colorB, bottom), paint);
                    NanoVG.nvgFillPaint(handle, paint);
                }
                NanoVG.nvgFill(handle);
            }
            case Vg.SCISSOR_PUSH -> {
                NanoVG.nvgSave(handle);
                NanoVG.nvgIntersectScissor(handle, a[p], a[p + 1], a[p + 2], a[p + 3]);
            }
            case Vg.SCISSOR_POP -> NanoVG.nvgRestore(handle);
            case Vg.LINE -> {
                NanoVG.nvgBeginPath(handle);
                NanoVG.nvgMoveTo(handle, a[p], a[p + 1]);
                NanoVG.nvgLineTo(handle, a[p + 2], a[p + 3]);
                NanoVG.nvgLineCap(handle, NanoVG.NVG_ROUND);
                NanoVG.nvgStrokeColor(handle, argb(colorA, unpackColor(a[p + 5], a[p + 6])));
                NanoVG.nvgStrokeWidth(handle, a[p + 4]);
                NanoVG.nvgStroke(handle);
            }
            case Vg.DISC -> {
                NanoVG.nvgBeginPath(handle);
                NanoVG.nvgCircle(handle, a[p], a[p + 1], a[p + 2]);
                NanoVG.nvgFillColor(handle, argb(colorA, unpackColor(a[p + 3], a[p + 4])));
                NanoVG.nvgFill(handle);
            }
            case Vg.ARC -> {
                NanoVG.nvgBeginPath(handle);
                NanoVG.nvgArc(handle, a[p], a[p + 1], a[p + 2], a[p + 3], a[p + 4], NanoVG.NVG_CW);
                NanoVG.nvgLineCap(handle, NanoVG.NVG_ROUND);
                NanoVG.nvgStrokeColor(handle, argb(colorA, unpackColor(a[p + 6], a[p + 7])));
                NanoVG.nvgStrokeWidth(handle, a[p + 5]);
                NanoVG.nvgStroke(handle);
            }
            case Vg.POLY -> {
                int n = (int) a[p];
                boolean fill = a[p + 1] > 0;
                NanoVG.nvgBeginPath(handle);
                for (int i = 0; i < n; i++) {
                    float px = a[p + 5 + i * 2], py = a[p + 6 + i * 2];
                    if (i == 0) NanoVG.nvgMoveTo(handle, px, py); else NanoVG.nvgLineTo(handle, px, py);
                }
                NanoVG.nvgClosePath(handle);
                int color = unpackColor(a[p + 3], a[p + 4]);
                if (fill) {
                    NanoVG.nvgFillColor(handle, argb(colorA, color));
                    NanoVG.nvgFill(handle);
                } else {
                    NanoVG.nvgLineJoin(handle, NanoVG.NVG_ROUND);
                    NanoVG.nvgStrokeColor(handle, argb(colorA, color));
                    NanoVG.nvgStrokeWidth(handle, a[p + 2]);
                    NanoVG.nvgStroke(handle);
                }
            }
            case Vg.LIGHT -> {
                float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3], r = a[p + 4], t = a[p + 8];
                int color = unpackColor(a[p + 9], a[p + 10]);
                NanoVG.nvgRadialGradient(handle, a[p + 5], a[p + 6], 0.0f, a[p + 7], argb(colorA, color),
                        argb(colorB, color & 0x00FFFFFF), paint);
                NanoVG.nvgBeginPath(handle);
                if (t > 0.0f) {
                    float half = t / 2.0f;
                    NanoVG.nvgRoundedRect(handle, x + half, y + half, w - t, h - t, Math.max(0.0f, r - half));
                    NanoVG.nvgStrokePaint(handle, paint);
                    NanoVG.nvgStrokeWidth(handle, t);
                    NanoVG.nvgStroke(handle);
                } else {
                    NanoVG.nvgRoundedRect(handle, x, y, w, h, r);
                    NanoVG.nvgFillPaint(handle, paint);
                    NanoVG.nvgFill(handle);
                }
            }
            case Vg.GLOW -> {
                float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3], r = a[p + 4], f = a[p + 5];
                int color = unpackColor(a[p + 6], a[p + 7]);
                NanoVG.nvgBoxGradient(handle, x, y, w, h, r, f, argb(colorA, color),
                        argb(colorB, color & 0x00FFFFFF), paint);
                NanoVG.nvgBeginPath(handle);
                NanoVG.nvgRect(handle, x - f, y - f, w + f * 2, h + f * 2);
                NanoVG.nvgRoundedRect(handle, x, y, w, h, r);
                NanoVG.nvgPathWinding(handle, NanoVG.NVG_HOLE);
                NanoVG.nvgFillPaint(handle, paint);
                NanoVG.nvgFill(handle);
            }
            case Vg.IMAGE -> {
                int id = image(resource);
                if (id < 0) return;
                float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3];
                NanoVG.nvgImagePattern(handle, x, y, w, h, 0.0f, id, a[p + 4], paint);
                NanoVG.nvgBeginPath(handle);
                NanoVG.nvgRect(handle, x, y, w, h);
                NanoVG.nvgFillPaint(handle, paint);
                NanoVG.nvgFill(handle);
            }
            default -> { }
        }
    }

    // ---- drawing helpers; all coordinates are in 720p-relative units ----

    public float unit() {
        return unit;
    }

    public int viewWidth() {
        return fallbackGraphics == null
                ? Math.round(Minecraft.getInstance().getWindow().getWidth() / unit)
                : NanoVgGuiFallback.viewWidth(unit);
    }

    public int viewHeight() {
        return fallbackGraphics == null
                ? Math.round(Minecraft.getInstance().getWindow().getHeight() / unit)
                : NanoVgGuiFallback.viewHeight(unit);
    }

    private NVGColor color(NVGColor target, int argb) {
        return NanoVG.nvgRGBA((byte) (argb >> 16), (byte) (argb >> 8), (byte) argb, (byte) (argb >>> 24), target);
    }

    public void roundRect(float x, float y, float w, float h, float radius, int argb) {
        if (fallbackGraphics != null) {
            NanoVgGuiFallback.roundRect(fallbackGraphics, x, y, w, h, radius, argb, unit);
            return;
        }
        NanoVG.nvgBeginPath(handle);
        NanoVG.nvgRoundedRect(handle, x * unit, y * unit, w * unit, h * unit, radius * unit);
        NanoVG.nvgFillColor(handle, color(colorA, argb));
        NanoVG.nvgFill(handle);
    }

    public void outline(float x, float y, float w, float h, float radius, float width, int argb) {
        if (fallbackGraphics != null) {
            NanoVgGuiFallback.outline(fallbackGraphics, x, y, w, h, radius, width, argb, unit);
            return;
        }
        float half = width * unit / 2.0f;
        NanoVG.nvgBeginPath(handle);
        NanoVG.nvgRoundedRect(handle, x * unit + half, y * unit + half, w * unit - half * 2,
                h * unit - half * 2, Math.max(0.0f, radius * unit - half));
        NanoVG.nvgStrokeColor(handle, color(colorA, argb));
        NanoVG.nvgStrokeWidth(handle, width * unit);
        NanoVG.nvgStroke(handle);
    }

    public void gradientRoundRect(float x, float y, float w, float h, float radius, int top, int bottom) {
        if (fallbackGraphics != null) {
            NanoVgGuiFallback.gradientRoundRect(fallbackGraphics, x, y, w, h, radius, top, bottom, unit);
            return;
        }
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
        if (fallbackGraphics != null) {
            NanoVgGuiFallback.shadow(fallbackGraphics, x, y, w, h, radius, blur, argb, unit);
            return;
        }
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
        if (fallbackGraphics != null) {
            NanoVgGuiFallback.disc(fallbackGraphics, cx, cy, radius, argb, unit);
            return;
        }
        NanoVG.nvgBeginPath(handle);
        NanoVG.nvgCircle(handle, cx * unit, cy * unit, radius * unit);
        NanoVG.nvgFillColor(handle, color(colorA, argb));
        NanoVG.nvgFill(handle);
    }

    /** Draws text with its vertical centre at {@code centerY}. */
    public void text(String value, float x, float centerY, float size, String font, int argb) {
        if (fallbackGraphics != null) {
            NanoVgGuiFallback.text(fallbackGraphics, value, x, centerY, size, font, argb, unit, false);
            return;
        }
        NanoVG.nvgFontFace(handle, font);
        NanoVG.nvgFontSize(handle, size * unit);
        NanoVG.nvgTextAlign(handle, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_MIDDLE);
        NanoVG.nvgFillColor(handle, color(colorA, argb));
        NanoVG.nvgText(handle, x * unit, centerY * unit, value);
    }

    public void textCentered(String value, float centerX, float centerY, float size, String font, int argb) {
        if (fallbackGraphics != null) {
            NanoVgGuiFallback.text(fallbackGraphics, value, centerX, centerY, size, font, argb, unit, true);
            return;
        }
        NanoVG.nvgFontFace(handle, font);
        NanoVG.nvgFontSize(handle, size * unit);
        NanoVG.nvgTextAlign(handle, NanoVG.NVG_ALIGN_CENTER | NanoVG.NVG_ALIGN_MIDDLE);
        NanoVG.nvgFillColor(handle, color(colorA, argb));
        NanoVG.nvgText(handle, centerX * unit, centerY * unit, value);
    }
}
