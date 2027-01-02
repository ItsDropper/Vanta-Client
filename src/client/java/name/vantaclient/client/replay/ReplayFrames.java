package name.vantaclient.client.replay;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/** The drawn world as a picture: shown in the editor's preview, or read back for a video. */
public final class ReplayFrames {
    private static final RenderPipeline SOLID = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("vanta", "pipeline/replay_preview"))
            .withVertexShader(Identifier.withDefaultNamespace("core/screentriangle"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("vanta", "core/replay_preview"))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER).build())
            .withColorTargetState(new ColorTargetState(
                    new BlendFunction(BlendFactor.ONE, BlendFactor.ZERO)))
            .withCull(false)
            .withDepthStencilState(java.util.Optional.empty())
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    private static Preview preview;

    private ReplayFrames() {}

    private static final class Preview implements AutoCloseable {
        private final int width;
        private final int height;
        private final GpuTexture texture;
        private final GpuTextureView view;
        private boolean filled;

        private Preview(int width, int height) {
            this.width = width;
            this.height = height;
            var device = RenderSystem.getDevice();
            texture = device.createTexture("Vanta replay preview",
                    GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, width, height,
                    1, 1);
            view = device.createTextureView(texture);
        }

        @Override
        public void close() {
            view.close();
            texture.close();
        }
    }

    /** Draws the world as it was last copied. The picture itself arrives later in the same frame. */
    public static void drawPreview(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (preview == null || preview.width != target.width || preview.height != target.height) {
            releasePreview();
            preview = new Preview(target.width, target.height);
        }
        if (!preview.filled) return;
        // The world is stored with its lowest row first.
        g.blit(preview.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), x, y, x + w, y + h, 0, 1, 1, 0);
    }

    /** Called when the world has been drawn and the interface has not. */
    static void copyToPreview(RenderTarget target) {
        if (preview == null || preview.width != target.width || preview.height != target.height) return;
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Vanta replay preview", net.minecraft.client.renderer.RenderPassLayouts.COLOR_ONLY, preview.view, java.util.Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(SOLID,
                    net.minecraft.client.renderer.RenderPassLayouts.COLOR_ONLY.subpass(0)));
            pass.setUniform("InSampler", target.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.draw(3, 1, 0, 0);
        }
        preview.filled = true;
    }

    static void releasePreview() {
        if (preview == null) return;
        preview.close();
        preview = null;
    }

    /** Reads frames back without making the game wait for the graphics card. */
    static final class Reader implements AutoCloseable {
        private final Deque<GpuBuffer> free = new ArrayDeque<>();
        private int width;
        private int height;
        private boolean closed;

        /** Hands over four bytes a pixel, lowest row first, a frame or two later. */
        void read(RenderTarget target, byte[] into, Consumer<byte[]> done) {
            int w = target.width;
            int h = target.height;
            if (w != width || h != height) {
                free.forEach(GpuBuffer::close);
                free.clear();
                width = w;
                height = h;
            }
            GpuBuffer buffer = free.isEmpty() ? RenderSystem.getDevice().createBuffer(() -> "Vanta replay frame",
                    GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) w * h * 4) : free.pop();
            RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(target.getColorTexture(), buffer, 0, 0);
            // This runs once the graphics card has finished the copy.
            RenderSystem.queueFencedTask(() -> {
                        try (var view = buffer.map(true, false)) {
                            view.data().get(0, into, 0, into.length);
                        }
                        if (closed || w != width || h != height) buffer.close();
                        else free.push(buffer);
                        done.accept(into);
                    });
        }

        @Override
        public void close() {
            closed = true;
            free.forEach(GpuBuffer::close);
            free.clear();
        }
    }
}
