package name.vantaclient.client.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import name.vantaclient.mixin.PostChainAccessor;
import name.vantaclient.mixin.PostPassAccessor;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A uniform block of the first pass of a post chain that is rewritten every frame. The buffer the chain
 * was loaded with cannot be written to, so it is swapped for one that can.
 */
final class PostUniforms {
    private static final int USAGE = 130; // UNIFORM | MAP_WRITE

    private final String block;
    private final int size;
    private PostChain chain;
    private GpuBuffer buffer;

    PostUniforms(String block, int size) {
        this.block = block;
        this.size = size;
    }

    void write(PostChain target, Consumer<Std140Builder> values) {
        if (target != chain || buffer == null) install(target);
        try (GpuBuffer.MappedView view =
                     RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer, false, true)) {
            values.accept(Std140Builder.intoBuffer(view.data()));
        }
    }

    private void install(PostChain target) {
        List<PostPass> passes = ((PostChainAccessor) target).dropperutils$getPasses();
        if (passes.isEmpty()) throw new IllegalStateException("Post chain has no passes: " + block);
        // A reloaded chain closes the buffers it holds, including the one installed before.
        buffer = create();
        chain = target;
        Map<String, GpuBuffer> uniforms = ((PostPassAccessor) passes.get(0)).dropperutils$getCustomUniforms();
        GpuBuffer displaced = uniforms.put(block, buffer);
        if (displaced != null && displaced != buffer) displaced.close();
    }

    private GpuBuffer create() {
        Object device = RenderSystem.getDevice();
        Supplier<String> label = () -> "dropperutils:" + block;
        try {
            Method method = device.getClass().getMethod("createBuffer", Supplier.class, int.class, long.class);
            return (GpuBuffer) method.invoke(device, label, USAGE, (long) size);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Uniform buffer allocation failed: " + block, error);
        }
    }

    /** Whether the graphics API in use maps clip depth to 0..1 instead of -1..1. */
    static boolean depthIsZeroToOne() {
        Object device = RenderSystem.getDevice();
        try {
            return (boolean) device.getClass().getMethod("isZZeroToOne").invoke(device);
        } catch (ReflectiveOperationException absent) {
            // Versions without this question only draw with OpenGL's -1..1 range.
            return false;
        }
    }
}
