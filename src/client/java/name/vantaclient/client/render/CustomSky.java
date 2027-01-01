package name.vantaclient.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.CustomSkyFeature;
import name.vantaclient.client.util.SkyImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Loads the chosen sky picture and draws it in place of the game's sky colour. */
public final class CustomSky {
    private static final Identifier EFFECT_ID = Identifier.fromNamespaceAndPath("dropperutils", "custom_sky");
    private static final Identifier TEXTURE_ID =
            Identifier.fromNamespaceAndPath("dropperutils", "textures/effect/custom_sky.png");
    private static final int WIDTH = 4096;
    private static final int HEIGHT = 2048;
    private static final int PREVIEW_W = 256;
    private static final int PREVIEW_H = 128;

    public enum Status { NONE, LOADING, READY, FAILED }

    private static final PostUniforms UNIFORMS = new PostUniforms("CustomSkyUniforms", 80);
    private static SkyTexture texture;
    private static String requested = "";
    private static Status status = Status.NONE;
    private static String problem = "";
    private static boolean renderFailed;
    private static boolean drawn;

    private CustomSky() {}

    public static Path folder() {
        Path folder = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("vanta")
                .resolve("skies");
        try {
            Files.createDirectories(folder);
        } catch (IOException ignored) {
            // Listing below simply comes back empty.
        }
        return folder;
    }

    /** The PNG files in the sky folder, by name. */
    public static List<String> files() {
        List<String> names = new ArrayList<>();
        try (Stream<Path> entries = Files.list(folder())) {
            entries.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.toLowerCase(Locale.ROOT).endsWith(".png"))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .forEach(names::add);
        } catch (IOException ignored) {
            // An unreadable folder has nothing to offer.
        }
        return names;
    }

    public static Status status() {
        return status;
    }

    public static String problem() {
        return problem;
    }

    /** Small panorama of a sky file, and the layout it was read as. */
    public record Preview(byte[] png, SkyImage.Layout layout, int width, int height) {}

    public static CompletableFuture<Preview> preview(String name) {
        Path path = folder().resolve(name);
        return CompletableFuture.supplyAsync(() -> {
            try {
                Source source = read(path);
                SkyImage.Layout layout = SkyImage.Layout.of(source.width, source.height);
                int[] small = SkyImage.toPanorama(source.pixels, source.width, source.height, layout,
                        PREVIEW_W, PREVIEW_H);
                return new Preview(SkyImage.png(small, PREVIEW_W, PREVIEW_H), layout, source.width, source.height);
            } catch (IOException | RuntimeException | OutOfMemoryError failure) {
                return new Preview(new byte[0], SkyImage.Layout.PANORAMA, 0, 0);
            }
        });
    }

    private record Source(int[] pixels, int width, int height) {}

    private static Source read(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path); NativeImage image = NativeImage.read(in)) {
            int width = image.getWidth();
            int height = image.getHeight();
            if ((long) width * height > 8192L * 8192L) throw new IOException("Picture is larger than 8192 x 8192");
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) pixels[y * width + x] = image.getPixel(x, y);
            }
            return new Source(pixels, width, height);
        }
    }

    /** Starts loading the chosen file unless it is already the one in use. */
    private static void follow(String name) {
        if (name.equals(requested)) return;
        requested = name;
        problem = "";
        renderFailed = false;
        if (name.isEmpty()) {
            status = Status.NONE;
            return;
        }
        status = Status.LOADING;
        Path path = folder().resolve(name);
        CompletableFuture.supplyAsync(() -> {
            try {
                Source source = read(path);
                int[] full = SkyImage.toPanorama(source.pixels, source.width, source.height,
                        SkyImage.Layout.of(source.width, source.height), WIDTH, HEIGHT);
                NativeImage image = new NativeImage(WIDTH, HEIGHT, false);
                for (int y = 0; y < HEIGHT; y++) {
                    for (int x = 0; x < WIDTH; x++) image.setPixel(x, y, full[y * WIDTH + x]);
                }
                return image;
            } catch (IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
        }).whenComplete((image, failure) -> Minecraft.getInstance().execute(() -> {
            if (!name.equals(requested)) {
                if (image != null) image.close();
                return;
            }
            if (failure != null) {
                status = Status.FAILED;
                Throwable cause = failure;
                while (cause.getCause() != null) cause = cause.getCause();
                problem = cause.getMessage() == null ? "This picture could not be read." : cause.getMessage();
                return;
            }
            upload(image);
            status = Status.READY;
        }));
    }

    private static void upload(NativeImage image) {
        boolean first = texture == null;
        if (first) texture = new SkyTexture();
        TextureResources old = texture.pixels;
        texture.pixels = TextureResources.from2dImage(() -> "Vanta custom sky", image,
                RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
        image.close();
        if (old != null) old.close();
        if (first) Minecraft.getInstance().getTextureManager().registerProvider(TEXTURE_ID, new Provider(texture));
    }

    /**
     * A loaded effect holds on to its texture handle, so the handle stays the same for the whole session
     * and only the picture behind it is swapped.
     */
    private static final class SkyTexture implements TextureHandle {
        private TextureResources pixels;

        @Override
        public GpuTextureView textureView() {
            return pixels.textureView();
        }

        @Override
        public GpuSampler sampler() {
            return pixels.sampler();
        }
    }

    private record Nothing() implements TextureProvider.IntermediaryResources {
        @Override
        public void close() {}
    }

    private record Provider(SkyTexture texture) implements TextureProvider<Nothing, SkyTexture> {
        @Override
        public Nothing prepareState(ResourceManager resources, Identifier id) {
            return new Nothing();
        }

        @Override
        public Nothing missingState() {
            return new Nothing();
        }

        @Override
        public SkyTexture createTexture(Nothing state, Identifier id) {
            return texture;
        }

        @Override
        public void dumpContents(Identifier id, Path path, SkyTexture handle) {}

        @Override
        public void releaseTexture(SkyTexture handle) {
            // Reloads hand the same picture out again, so there is nothing to free here.
        }
    }

    /** Loads ahead of the first frame that needs it; also used by the picker. */
    public static void tick() {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        if (CustomSkyFeature.INSTANCE.isEnabled()) follow(config.skyFile);
    }

    /** Forgets the last frame's sky before this frame's is drawn. */
    public static void beginFrame() {
        drawn = false;
        tick();
    }

    public static boolean drewThisFrame() {
        return drawn;
    }

    public static boolean active() {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        return CustomSkyFeature.INSTANCE.isEnabled() && !renderFailed && status == Status.READY
                && config.skyFile.equals(requested) && config.skyOpacity > 0;
    }

    /** Whether the game's own sun, moon and stars should be left out. */
    public static boolean hidesSun() {
        return active() && !DropperUtilsConfig.get().skyShowSun;
    }

    /** Draws over {@code target}, which holds only the cleared fog colour yet. Returns whether it drew. */
    public static boolean render(RenderTarget target, GraphicsResourceAllocator allocator) {
        tick();
        Minecraft client = Minecraft.getInstance();
        if (!active() || !WorldView.valid() || client.level == null) return false;
        DropperUtilsConfig config = DropperUtilsConfig.get();
        try {
            PostChain chain = client.getShaderManager().getPostChain(EFFECT_ID, LevelTargetBundle.MAIN_TARGETS);
            if (chain == null) return false;
            // Storm clouds take the sky over, as they do the game's own.
            float rain = client.level.getRainLevel(client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            float opacity = config.skyOpacity / 100.0f * (1.0f - 0.75f * rain);
            float horizon = config.skyHorizon / 100.0f * 0.45f;
            double spin = System.currentTimeMillis() % 3_600_000L / 60_000.0 * config.skySpin;
            float turn = (float) (((config.skyTurn + spin) % 360.0) / 360.0);
            float additive = config.skyAdditive ? 1.0f : 0.0f;
            Matrix4f inverse = WorldView.viewProjection(new Matrix4f()).invert();
            UNIFORMS.write(chain, data -> data.putMat4f(inverse).putVec4(opacity, horizon, turn, additive));
            chain.process(target, allocator);
            drawn = true;
            return true;
        } catch (Throwable error) {
            renderFailed = true;
            System.err.println("[Vanta Client] Custom sky failed; choose the sky again to retry.");
            error.printStackTrace();
            return false;
        }
    }
}
