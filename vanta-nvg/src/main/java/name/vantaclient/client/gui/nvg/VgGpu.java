package name.vantaclient.client.gui.nvg;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Vector renderer built only on Blaze3D ({@code RenderPipeline}, {@code RenderPass}, {@code GpuDevice}), so it
 * draws the same recorded {@link Vg} commands as the OpenGL NanoVG path on any backend, including Vulkan.
 * Shapes are analytic signed-distance quads (see {@code core/vg.fsh}); text comes from {@link VgFont}.
 * Every shape is one draw with its parameters in a uniform-buffer slice; vertices and parameters for the
 * whole frame are uploaded in two writes.
 */
final class VgGpu implements VgBackend {
    private static final int FLOATS_PER_VERTEX = 5;
    private static final int PARAM_VECS = 10;
    private static final int PARAM_FLOATS = PARAM_VECS * 4;
    private static final int PARAM_BYTES = PARAM_FLOATS * 4;

    static final int MODE_FILL = 0, MODE_STROKE = 1, MODE_LINE = 2, MODE_ARC = 3, MODE_POLY = 4,
            MODE_IMAGE = 5, MODE_TEXT = 6, MODE_LIGHT = 7, MODE_GLOW = 8;

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("vanta", "pipeline/vector"))
            .withVertexShader(Identifier.fromNamespaceAndPath("vanta", "core/vg"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("vanta", "core/vg"))
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("VgParams", UniformType.UNIFORM_BUFFER)
                    .build())
            .withColorTargetState(new ColorTargetState(
                    new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA)))
            .withCull(false)
            .withDepthStencilState(java.util.Optional.empty())
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    private static VgGpu instance;
    private static boolean failed;
    private static VgFont measureFont;

    // ---- frame state ----
    private float[] verts = new float[FLOATS_PER_VERTEX * 6 * 512];
    private int vertCount;
    private float[] params = new float[PARAM_FLOATS * 512];
    private int[] drawFirst = new int[512];
    private GpuTextureView[] drawView = new GpuTextureView[512];
    private int drawCount;
    private int currentDraw = -1;
    private final ArrayList<float[]> clips = new ArrayList<>();
    private float[] clip = new float[4];
    private float width, height;

    // ---- GPU resources ----
    private final GpuDevice device;
    private final VgFont font = new VgFont();
    private final GpuTexture atlasTexture;
    private final GpuTextureView atlasView;
    private final GpuSampler atlasSampler;
    private final GpuSampler imageSampler;
    private static final int SLOTS = 6;
    private final GpuBuffer[] vertexBuffers = new GpuBuffer[SLOTS];
    private final GpuBuffer[] uniformBuffers = new GpuBuffer[SLOTS];
    private int slot;
    private final Map<String, GpuTextureView> images = new HashMap<>();
    private final Map<String, int[]> imageSizes = new HashMap<>();
    private final Map<Long, Float> widths = new HashMap<>();

    private VgGpu(GpuDevice device) {
        this.device = device;
        this.atlasTexture = device.createTexture("Vanta vector glyph atlas",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.R8_UNORM,
                VgFont.ATLAS, VgFont.ATLAS, 1, 1);
        this.atlasView = device.createTextureView(atlasTexture);
        this.atlasSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        this.imageSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true);
        font.reset();
    }

    /** True when the Blaze3D renderer can draw on the active device; initializes it on first use. */
    static boolean available() {
        if (failed) return false;
        if (instance != null) return true;
        try {
            GpuDevice device = RenderSystem.tryGetDevice();
            if (device == null) return false;
            instance = new VgGpu(device);
            return true;
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    static void fail(Throwable t) {
        failed = true;
        System.err.println("[Vanta] Blaze3D vector renderer disabled, using GuiGraphicsExtractor: " + t);
        t.printStackTrace();
    }

    /** Advance of {@code text} in pixels, or -1 when no font could be loaded. */
    static float measure(int slot, float size, String text) {
        try {
            if (measureFont == null) measureFont = instance != null ? instance.font : new VgFont();
            VgGpu gpu = instance;
            Map<Long, Float> cache = gpu != null ? gpu.widths : MEASURE_CACHE;
            long key = ((long) text.hashCode() << 32) ^ ((long) slot << 24) ^ Float.floatToIntBits(size);
            Float cached = cache.get(key);
            if (cached != null) return cached;
            float w = measureFont.measure(slot, size, text);
            if (cache.size() > 8192) cache.clear();
            cache.put(key, w);
            return w;
        } catch (Throwable t) {
            return -1.0f;
        }
    }

    private static final Map<Long, Float> MEASURE_CACHE = new HashMap<>();

    /** Replays the recorded commands and draws them into Minecraft's main render target. */
    static void render() {
        if (!available()) return;
        instance.renderFrame();
    }

    private void renderFrame() {
        var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        width = target.width;
        height = target.height;
        if (width <= 0 || height <= 0) return;
        if (font.isFull()) {
            font.reset();
        }
        vertCount = 0;
        drawCount = 0;
        currentDraw = -1;
        clips.clear();
        clip = new float[]{0, 0, width, height};
        Vg.replay(this);
        if (drawCount == 0) return;

        // A frame draws twice (under the GUI and over it), and the GPU may still be reading last frame's.
        // Each draw gets buffers of its own so neither can overwrite the other.
        slot = (slot + 1) % SLOTS;
        GpuBuffer vertexBuffer = vertexBuffers[slot];
        GpuBuffer uniformBuffer = uniformBuffers[slot];
        CommandEncoder encoder = device.createCommandEncoder();
        int[] dirty = font.takeDirtyRows();
        if (dirty != null) {
            encoder.writeToTexture(atlasTexture, font.rows(dirty[0], dirty[1]), 0, 0,
                    0, dirty[0], VgFont.ATLAS, dirty[1] - dirty[0] + 1);
        }

        long vertexBytes = (long) vertCount * FLOATS_PER_VERTEX * 4;
        int alignment = Math.max(device.getDeviceInfo().limits().minUniformOffsetAlignment(), 1);
        int stride = (PARAM_BYTES + alignment - 1) / alignment * alignment;
        long uniformBytes = (long) stride * drawCount;
        if (vertexBuffer == null || vertexBuffer.size() < vertexBytes) {
            if (vertexBuffer != null) vertexBuffer.close();
            vertexBuffer = vertexBuffers[slot] = device.createBuffer(() -> "Vanta vector vertices",
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, Math.max(vertexBytes, 1L << 18));
        }
        if (uniformBuffer == null || uniformBuffer.size() < uniformBytes) {
            if (uniformBuffer != null) uniformBuffer.close();
            uniformBuffer = uniformBuffers[slot] = device.createBuffer(() -> "Vanta vector parameters",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, Math.max(uniformBytes, 1L << 18));
        }

        ByteBuffer vertexData = MemoryUtil.memAlloc((int) vertexBytes).order(ByteOrder.nativeOrder());
        ByteBuffer uniformData = MemoryUtil.memCalloc((int) uniformBytes).order(ByteOrder.nativeOrder());
        try {
            vertexData.asFloatBuffer().put(verts, 0, vertCount * FLOATS_PER_VERTEX);
            for (int i = 0; i < drawCount; i++) {
                uniformData.position(i * stride);
                uniformData.asFloatBuffer().put(params, i * PARAM_FLOATS, PARAM_FLOATS);
            }
            uniformData.clear();
            encoder.writeToBuffer(vertexBuffer.slice(0, vertexBytes), vertexData);
            encoder.writeToBuffer(uniformBuffer.slice(0, uniformBytes), uniformData);
        } finally {
            MemoryUtil.memFree(vertexData);
            MemoryUtil.memFree(uniformData);
        }

        try (RenderPass pass = encoder.createRenderPass(() -> "Vanta vector UI",
                net.minecraft.client.renderer.RenderPassLayouts.COLOR_ONLY, target.getColorTextureView(),
                java.util.Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE,
                    net.minecraft.client.renderer.RenderPassLayouts.COLOR_ONLY.subpass(0)));
            pass.setVertexBuffer(0, vertexBuffer.slice());
            for (int i = 0; i < drawCount; i++) {
                int first = drawFirst[i];
                int end = i + 1 < drawCount ? drawFirst[i + 1] : vertCount;
                if (end <= first) continue;
                GpuTextureView view = drawView[i];
                boolean image = view != null;
                pass.setUniform("VgParams", uniformBuffer.slice((long) i * stride, PARAM_BYTES));
                pass.setUniform("Sampler0", image ? view : atlasView, image ? imageSampler : atlasSampler);
                pass.draw(end - first, 1, first, 0);
            }
        }
    }

    // ---- draw bookkeeping ----

    private int beginDraw(int mode, GpuTextureView view) {
        if (drawCount == drawFirst.length) {
            drawFirst = Arrays.copyOf(drawFirst, drawCount * 2);
            drawView = Arrays.copyOf(drawView, drawCount * 2);
            params = Arrays.copyOf(params, params.length * 2);
        }
        int d = drawCount++;
        drawFirst[d] = vertCount;
        drawView[d] = view;
        int b = d * PARAM_FLOATS;
        Arrays.fill(params, b, b + PARAM_FLOATS, 0.0f);
        params[b] = width;
        params[b + 1] = height;
        params[b + 2] = mode;
        params[b + 3] = 1.0f;
        params[b + 4] = clip[0];
        params[b + 5] = clip[1];
        params[b + 6] = clip[2];
        params[b + 7] = clip[3];
        currentDraw = d;
        return b;
    }

    /** Drops the draw just begun if it produced no vertices. */
    private void endDraw() {
        if (currentDraw >= 0 && drawFirst[currentDraw] == vertCount) drawCount--;
        currentDraw = -1;
    }

    private void vec(int base, int slot, float x, float y, float z, float w) {
        int i = base + slot * 4;
        params[i] = x;
        params[i + 1] = y;
        params[i + 2] = z;
        params[i + 3] = w;
    }

    private void color(int base, int slot, int argb) {
        vec(base, slot, ((argb >> 16) & 0xFF) / 255.0f, ((argb >> 8) & 0xFF) / 255.0f, (argb & 0xFF) / 255.0f,
                ((argb >>> 24) & 0xFF) / 255.0f);
    }

    private static int unpack(float hi, float lo) {
        return ((int) hi << 16) | (int) lo;
    }

    private void vertex(float x, float y, float u, float v) {
        int need = (vertCount + 1) * FLOATS_PER_VERTEX;
        if (need > verts.length) verts = Arrays.copyOf(verts, verts.length * 2);
        int i = vertCount * FLOATS_PER_VERTEX;
        verts[i] = x;
        verts[i + 1] = y;
        verts[i + 2] = 0.0f;
        verts[i + 3] = u;
        verts[i + 4] = v;
        vertCount++;
    }

    private void quad(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1) {
        vertex(x0, y0, u0, v0);
        vertex(x1, y0, u1, v0);
        vertex(x1, y1, u1, v1);
        vertex(x0, y0, u0, v0);
        vertex(x1, y1, u1, v1);
        vertex(x0, y1, u0, v1);
    }

    /** Emits a quad over the intersection of the bounds and the active clip, unless empty. */
    private void clippedQuad(float x0, float y0, float x1, float y1) {
        x0 = Math.max(x0, clip[0]);
        y0 = Math.max(y0, clip[1]);
        x1 = Math.min(x1, clip[2]);
        y1 = Math.min(y1, clip[3]);
        if (x1 <= x0 || y1 <= y0) return;
        quad(x0, y0, x1, y1, 0, 0, 0, 0);
    }

    // ---- command execution ----

    @Override
    public void execute(int op, float[] a, int p, String text, String resource) {
        switch (op) {
            case Vg.FILL -> fillRect(a[p], a[p + 1], a[p + 2], a[p + 3], a[p + 4], a[p + 5], a[p + 6], a[p + 7],
                    unpack(a[p + 8], a[p + 9]), unpack(a[p + 10], a[p + 11]), clip);
            case Vg.STROKE -> {
                float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3], r = a[p + 4], t = a[p + 5];
                float half = t / 2.0f;
                int b = beginDraw(MODE_STROKE, null);
                float cr = Math.max(0.0f, r - half);
                vec(b, 2, x + half, y + half, w - t, h - t);
                vec(b, 3, cr, cr, cr, cr);
                color(b, 4, unpack(a[p + 6], a[p + 7]));
                vec(b, 6, 0, 0, t, 0);
                clippedQuad(x - 1, y - 1, x + w + 1, y + h + 1);
                endDraw();
            }
            case Vg.TEXT -> text(a, p, text);
            case Vg.FILL_HOLE -> fillHole(a, p);
            case Vg.SCISSOR_PUSH -> {
                clips.add(clip);
                float x0 = Math.max(clip[0], a[p]), y0 = Math.max(clip[1], a[p + 1]);
                float x1 = Math.min(clip[2], a[p] + a[p + 2]), y1 = Math.min(clip[3], a[p + 1] + a[p + 3]);
                clip = new float[]{x0, y0, Math.max(x0, x1), Math.max(y0, y1)};
            }
            case Vg.SCISSOR_POP -> {
                if (!clips.isEmpty()) clip = clips.remove(clips.size() - 1);
            }
            case Vg.LINE -> capsule(a[p], a[p + 1], a[p + 2], a[p + 3], a[p + 4], unpack(a[p + 5], a[p + 6]));
            case Vg.DISC -> capsule(a[p], a[p + 1], a[p], a[p + 1], a[p + 2] * 2.0f, unpack(a[p + 3], a[p + 4]));
            case Vg.ARC -> arc(a, p);
            case Vg.POLY -> poly(a, p);
            case Vg.IMAGE -> image(a, p, resource);
            case Vg.LIGHT -> {
                float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3], r = a[p + 4];
                float lx = a[p + 5], ly = a[p + 6], reach = a[p + 7];
                int b = beginDraw(MODE_LIGHT, null);
                vec(b, 2, x, y, w, h);
                vec(b, 3, r, r, r, r);
                color(b, 4, unpack(a[p + 9], a[p + 10]));
                vec(b, 7, lx, ly, reach, a[p + 8]);
                clippedQuad(Math.max(x - 1, lx - reach), Math.max(y - 1, ly - reach),
                        Math.min(x + w + 1, lx + reach), Math.min(y + h + 1, ly + reach));
                endDraw();
            }
            case Vg.GLOW -> {
                float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3], r = a[p + 4], f = a[p + 5];
                int b = beginDraw(MODE_GLOW, null);
                vec(b, 2, x, y, w, h);
                vec(b, 3, r, r, r, r);
                color(b, 4, unpack(a[p + 6], a[p + 7]));
                vec(b, 7, f, 0, 0, 0);
                clippedQuad(x - f, y - f, x + w + f, y + h + f);
                endDraw();
            }
            default -> { }
        }
    }

    private void fillRect(float x, float y, float w, float h, float r0, float r1, float r2, float r3,
                          int top, int bottom, float[] bounds) {
        int b = beginDraw(MODE_FILL, null);
        vec(b, 2, x, y, w, h);
        vec(b, 3, r0, r1, r2, r3);
        color(b, 4, top);
        color(b, 5, bottom);
        vec(b, 6, y, y + h, 0, 0);
        float x0 = Math.max(x - 1, bounds[0]), y0 = Math.max(y - 1, bounds[1]);
        float x1 = Math.min(x + w + 1, bounds[2]), y1 = Math.min(y + h + 1, bounds[3]);
        if (x1 > x0 && y1 > y0) quad(x0, y0, x1, y1, 0, 0, 0, 0);
        endDraw();
    }

    /** Fills a shape with rectangular holes: the outer shape is drawn in pieces that tile around each hole. */
    private void fillHole(float[] a, int p) {
        float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3], r = a[p + 4];
        int top = unpack(a[p + 5], a[p + 6]), bottom = unpack(a[p + 7], a[p + 8]);
        int holes = (int) a[p + 9];
        List<float[]> pieces = new ArrayList<>();
        pieces.add(new float[]{x - 1, y - 1, x + w + 1, y + h + 1});
        for (int i = 0; i < holes; i++) {
            int q = p + 10 + i * 4;
            float hx0 = a[q], hy0 = a[q + 1], hx1 = a[q] + a[q + 2], hy1 = a[q + 1] + a[q + 3];
            List<float[]> next = new ArrayList<>();
            for (float[] piece : pieces) {
                if (hx1 <= piece[0] || hx0 >= piece[2] || hy1 <= piece[1] || hy0 >= piece[3]) {
                    next.add(piece);
                    continue;
                }
                if (hy0 > piece[1]) next.add(new float[]{piece[0], piece[1], piece[2], hy0});
                if (hy1 < piece[3]) next.add(new float[]{piece[0], hy1, piece[2], piece[3]});
                float my0 = Math.max(piece[1], hy0), my1 = Math.min(piece[3], hy1);
                if (hx0 > piece[0]) next.add(new float[]{piece[0], my0, hx0, my1});
                if (hx1 < piece[2]) next.add(new float[]{hx1, my0, piece[2], my1});
            }
            pieces = next;
        }
        for (float[] piece : pieces) {
            float[] bounds = {Math.max(piece[0], clip[0]), Math.max(piece[1], clip[1]),
                    Math.min(piece[2], clip[2]), Math.min(piece[3], clip[3])};
            int b = beginDraw(MODE_FILL, null);
            vec(b, 2, x, y, w, h);
            vec(b, 3, r, r, r, r);
            color(b, 4, top);
            color(b, 5, bottom);
            vec(b, 6, y, y + h, 0, 0);
            // The shader clips to the intersection of the piece and the scissor.
            params[b + 4] = bounds[0];
            params[b + 5] = bounds[1];
            params[b + 6] = bounds[2];
            params[b + 7] = bounds[3];
            if (bounds[2] > bounds[0] && bounds[3] > bounds[1]) quad(bounds[0], bounds[1], bounds[2], bounds[3], 0, 0, 0, 0);
            endDraw();
        }
    }

    private void capsule(float x1, float y1, float x2, float y2, float width, int argb) {
        int b = beginDraw(MODE_LINE, null);
        vec(b, 4, 0, 0, 0, 0);
        color(b, 4, argb);
        vec(b, 7, x1, y1, x2, y2);
        vec(b, 8, width, 0, 0, 0);
        float pad = Math.max(width, 1.0f) * 0.5f + 1.0f;
        clippedQuad(Math.min(x1, x2) - pad, Math.min(y1, y2) - pad, Math.max(x1, x2) + pad, Math.max(y1, y2) + pad);
        endDraw();
    }

    private void arc(float[] a, int p) {
        float cx = a[p], cy = a[p + 1], r = a[p + 2], from = a[p + 3], to = a[p + 4], w = a[p + 5];
        float tau = (float) (Math.PI * 2.0);
        float da = to - from;
        if (Math.abs(da) >= tau) da = tau; else while (da < 0.0f) da += tau;
        int b = beginDraw(MODE_ARC, null);
        color(b, 4, unpack(a[p + 6], a[p + 7]));
        vec(b, 7, cx, cy, r, w);
        vec(b, 8, from, da, 0, 0);
        float ext = r + Math.max(w, 1.0f) * 0.5f + 1.0f;
        clippedQuad(cx - ext, cy - ext, cx + ext, cy + ext);
        endDraw();
    }

    private void poly(float[] a, int p) {
        int n = (int) a[p];
        boolean fill = a[p + 1] > 0;
        float thickness = a[p + 2];
        int argb = unpack(a[p + 3], a[p + 4]);
        // Drop consecutive duplicates and an explicit closing point.
        float[] pts = new float[n * 2];
        int m = 0;
        for (int i = 0; i < n; i++) {
            float x = a[p + 5 + i * 2], y = a[p + 6 + i * 2];
            if (m > 0 && pts[(m - 1) * 2] == x && pts[(m - 1) * 2 + 1] == y) continue;
            pts[m * 2] = x;
            pts[m * 2 + 1] = y;
            m++;
        }
        if (m > 1 && pts[0] == pts[(m - 1) * 2] && pts[1] == pts[(m - 1) * 2 + 1]) m--;
        if (m < 2) return;
        if (!fill) {
            for (int i = 0; i < m; i++) {
                int j = (i + 1) % m;
                if (m == 2 && i == 1) break;
                capsule(pts[i * 2], pts[i * 2 + 1], pts[j * 2], pts[j * 2 + 1], thickness, argb);
            }
            return;
        }
        if (m < 3) return;
        float area = PolyTriangulator.signedArea(pts, m);
        if (Math.abs(area) < 1.0e-4f) return;
        float sign = area > 0 ? 1.0f : -1.0f;
        float[] inner = new float[m * 2], outer = new float[m * 2];
        for (int i = 0; i < m; i++) {
            int prev = (i + m - 1) % m, next = (i + 1) % m;
            float[] n0 = outward(pts, prev, i, sign), n1 = outward(pts, i, next, sign);
            float nx = n0[0] + n1[0], ny = n0[1] + n1[1];
            float len = (float) Math.hypot(nx, ny);
            if (len < 1.0e-5f) {
                nx = n1[0];
                ny = n1[1];
            } else {
                nx /= len;
                ny /= len;
            }
            float miter = Math.min(3.0f, 1.0f / Math.max(0.35f, nx * n1[0] + ny * n1[1]));
            inner[i * 2] = pts[i * 2] - nx * 0.5f * miter;
            inner[i * 2 + 1] = pts[i * 2 + 1] - ny * 0.5f * miter;
            outer[i * 2] = pts[i * 2] + nx * 0.5f * miter;
            outer[i * 2 + 1] = pts[i * 2 + 1] + ny * 0.5f * miter;
        }
        int b = beginDraw(MODE_POLY, null);
        color(b, 4, argb);
        int[] tris = PolyTriangulator.triangulate(inner, m);
        for (int t = 0; t < tris.length; t++) {
            vertex(inner[tris[t] * 2], inner[tris[t] * 2 + 1], 1.0f, 0.0f);
        }
        for (int i = 0; i < m; i++) {
            int j = (i + 1) % m;
            vertex(inner[i * 2], inner[i * 2 + 1], 1, 0);
            vertex(inner[j * 2], inner[j * 2 + 1], 1, 0);
            vertex(outer[j * 2], outer[j * 2 + 1], 0, 0);
            vertex(inner[i * 2], inner[i * 2 + 1], 1, 0);
            vertex(outer[j * 2], outer[j * 2 + 1], 0, 0);
            vertex(outer[i * 2], outer[i * 2 + 1], 0, 0);
        }
        endDraw();
    }

    private static float[] outward(float[] pts, int from, int to, float sign) {
        float dx = pts[to * 2] - pts[from * 2], dy = pts[to * 2 + 1] - pts[from * 2 + 1];
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0e-6f) return new float[]{0, 0};
        return new float[]{sign * dy / len, -sign * dx / len};
    }

    private void text(float[] a, int p, String value) {
        if (value == null || value.isEmpty()) return;
        int slot = (int) a[p + 3];
        int b = beginDraw(MODE_TEXT, null);
        color(b, 4, unpack(a[p + 4], a[p + 5]));
        final float inv = 1.0f / VgFont.ATLAS;
        font.layout(slot, a[p + 2], value, a[p], a[p + 1], (x0, y0, x1, y1, u0, v0, u1, v1) -> {
            if (x1 <= clip[0] || x0 >= clip[2] || y1 <= clip[1] || y0 >= clip[3]) return;
            quad(x0, y0, x1, y1, u0 * inv, v0 * inv, u1 * inv, v1 * inv);
        });
        endDraw();
    }

    private void image(float[] a, int p, String resource) {
        GpuTextureView view = imageView(resource);
        if (view == null) return;
        float x = a[p], y = a[p + 1], w = a[p + 2], h = a[p + 3];
        float x0 = Math.max(x, clip[0]), y0 = Math.max(y, clip[1]);
        float x1 = Math.min(x + w, clip[2]), y1 = Math.min(y + h, clip[3]);
        if (x1 <= x0 || y1 <= y0 || w <= 0 || h <= 0) return;
        int b = beginDraw(MODE_IMAGE, view);
        params[b + 3] = a[p + 4];
        quad(x0, y0, x1, y1, (x0 - x) / w, (y0 - y) / h, (x1 - x) / w, (y1 - y) / h);
        endDraw();
    }

    // ---- images ----

    private GpuTextureView imageView(String resource) {
        if (images.containsKey(resource)) return images.get(resource);
        GpuTextureView view = null;
        try {
            byte[] bytes;
            if (resource.startsWith("mem:")) {
                bytes = Vg.encoded(resource);
            } else {
                try (InputStream in = VgGpu.class.getResourceAsStream(resource)) {
                    bytes = in == null ? null : in.readAllBytes();
                }
            }
            if (bytes != null) view = upload(resource, bytes);
        } catch (IOException | RuntimeException e) {
            System.err.println("[Vanta] vector image failed: " + resource + ": " + e);
        }
        images.put(resource, view);
        return view;
    }

    private GpuTextureView upload(String label, byte[] encoded) {
        ByteBuffer source = MemoryUtil.memAlloc(encoded.length);
        source.put(encoded).flip();
        ByteBuffer pixels = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), channels = stack.mallocInt(1);
            pixels = STBImage.stbi_load_from_memory(source, w, h, channels, 4);
            if (pixels == null) throw new IllegalStateException("undecodable image: " + STBImage.stbi_failure_reason());
            int width = w.get(0), height = h.get(0);
            if (width <= 0 || height <= 0 || width > device.getDeviceInfo().limits().maxTextureSize()
                    || height > device.getDeviceInfo().limits().maxTextureSize()) {
                throw new IllegalStateException("unsupported image size " + width + "x" + height);
            }
            int levels = 1;
            while ((width >> levels) > 0 && (height >> levels) > 0) levels++;
            GpuTexture texture = device.createTexture("Vanta vector image " + label,
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM,
                    width, height, 1, levels);
            CommandEncoder encoder = device.createCommandEncoder();
            byte[] level = new byte[width * height * 4];
            pixels.get(0, level);
            int lw = width, lh = height;
            for (int mip = 0; mip < levels; mip++) {
                ByteBuffer data = MemoryUtil.memAlloc(lw * lh * 4);
                try {
                    data.put(level, 0, lw * lh * 4).flip();
                    encoder.writeToTexture(texture, data, mip, 0, 0, 0, lw, lh);
                } finally {
                    MemoryUtil.memFree(data);
                }
                if (mip + 1 < levels) {
                    int nw = Math.max(1, lw >> 1), nh = Math.max(1, lh >> 1);
                    level = downsample(level, lw, lh, nw, nh);
                    lw = nw;
                    lh = nh;
                }
            }
            imageSizes.put(label, new int[]{width, height});
            return device.createTextureView(texture);
        } finally {
            if (pixels != null) STBImage.stbi_image_free(pixels);
            MemoryUtil.memFree(source);
        }
    }

    /** Alpha-weighted 2x2 box filter so transparent texels do not darken the edges of mip levels. */
    private static byte[] downsample(byte[] src, int sw, int sh, int dw, int dh) {
        byte[] out = new byte[dw * dh * 4];
        for (int y = 0; y < dh; y++) {
            for (int x = 0; x < dw; x++) {
                float r = 0, g = 0, b = 0, al = 0;
                for (int oy = 0; oy < 2; oy++) {
                    for (int ox = 0; ox < 2; ox++) {
                        int sx = Math.min(sw - 1, x * 2 + ox), sy = Math.min(sh - 1, y * 2 + oy);
                        int i = (sy * sw + sx) * 4;
                        float alpha = (src[i + 3] & 0xFF) / 255.0f;
                        r += (src[i] & 0xFF) * alpha;
                        g += (src[i + 1] & 0xFF) * alpha;
                        b += (src[i + 2] & 0xFF) * alpha;
                        al += alpha;
                    }
                }
                int o = (y * dw + x) * 4;
                if (al > 0.0f) {
                    out[o] = (byte) Math.round(r / al);
                    out[o + 1] = (byte) Math.round(g / al);
                    out[o + 2] = (byte) Math.round(b / al);
                }
                out[o + 3] = (byte) Math.round(al / 4.0f * 255.0f);
            }
        }
        return out;
    }
}
