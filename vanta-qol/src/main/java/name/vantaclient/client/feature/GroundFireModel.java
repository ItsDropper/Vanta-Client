package name.vantaclient.client.feature;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Scales the baked quads of fire and soul fire block models.
 *
 * Minecraft 26.1 meshes chunk blocks through {@code ModelBlockRenderer.tesselateBlock} into a
 * {@code BlockQuadOutput}, taking quads from {@link BlockStateModel#collectParts}. The model
 * wrapper hands out parts whose quads are rebuilt with a vertically scaled position, so the
 * geometry changes at the source and needs no mixin. The scale is read on every call, so a
 * changed setting takes effect when the affected chunk sections are rebuilt.
 */
public final class GroundFireModel implements BlockStateModel {
    /** Counts collectParts calls that were actually scaled; read by the in-game test. */
    public static final AtomicInteger SCALED_COLLECTS = new AtomicInteger();

    private final BlockStateModel delegate;
    /** Scaled copies of the delegate's parts for {@link #cacheScale}; chunk workers call concurrently. */
    private final Map<BlockStateModelPart, BlockStateModelPart> cache = new ConcurrentHashMap<>();
    private volatile float cacheScale = 1.0f;

    private GroundFireModel(BlockStateModel delegate) {
        this.delegate = delegate;
    }

    public static void register() {
        ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, modelContext) -> {
            BlockState state = modelContext.state();
            return state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) ? new GroundFireModel(model) : model;
        }));
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
        float scale = GroundFireHeightFeature.isActive() ? GroundFireHeightFeature.getHeightScale() : 1.0f;
        if (!Float.isFinite(scale) || Math.abs(scale - 1.0f) <= 0.0001f) {
            delegate.collectParts(random, output);
            return;
        }
        List<BlockStateModelPart> parts = new ArrayList<>();
        delegate.collectParts(random, parts);
        synchronized (cache) {
            if (Float.compare(cacheScale, scale) != 0) {
                cache.clear();
                cacheScale = scale;
            }
        }
        for (BlockStateModelPart part : parts) {
            output.add(cache.computeIfAbsent(part, original -> new ScaledPart(original, scale)));
        }
        SCALED_COLLECTS.incrementAndGet();
    }

    @Override
    public Material.Baked particleMaterial() {
        return delegate.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return delegate.materialFlags();
    }

    /** A part whose quads keep their texture, tint and shading but have a scaled Y. */
    private static final class ScaledPart implements BlockStateModelPart {
        private final BlockStateModelPart original;
        private final float scale;
        private final Map<Direction, List<BakedQuad>> quads = new ConcurrentHashMap<>();
        private volatile List<BakedQuad> unculled;

        ScaledPart(BlockStateModelPart original, float scale) {
            this.original = original;
            this.scale = scale;
        }

        @Override
        public List<BakedQuad> getQuads(Direction direction) {
            if (direction == null) {
                List<BakedQuad> cached = unculled;
                if (cached == null) {
                    cached = scaleAll(original.getQuads(null));
                    unculled = cached;
                }
                return cached;
            }
            return quads.computeIfAbsent(direction, d -> scaleAll(original.getQuads(d)));
        }

        private List<BakedQuad> scaleAll(List<BakedQuad> source) {
            List<BakedQuad> out = new ArrayList<>(source.size());
            for (BakedQuad quad : source) {
                out.add(new BakedQuad(
                        scaled(quad.position0()), scaled(quad.position1()),
                        scaled(quad.position2()), scaled(quad.position3()),
                        quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
                        quad.direction(), quad.materialInfo()));
            }
            return List.copyOf(out);
        }

        private Vector3fc scaled(Vector3fc position) {
            return new Vector3f(position.x(), position.y() * scale, position.z());
        }

        @Override
        public boolean useAmbientOcclusion() {
            return original.useAmbientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial() {
            return original.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return original.materialFlags();
        }
    }
}
