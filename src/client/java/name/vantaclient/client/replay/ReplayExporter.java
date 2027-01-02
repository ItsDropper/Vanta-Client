package name.vantaclient.client.replay;

import com.mojang.blaze3d.pipeline.RenderTarget;
import name.vantaclient.client.gui.VantaNotificationManager;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Renders the edit frame by frame. Game time is taken over, so every video frame is exactly one
 * sixtieth (or thirtieth) of a second of the edit, however long it takes to draw and encode.
 */
public final class ReplayExporter {
    /** {@code aspect} 0 keeps the window's shape; {@code maxShort} 0 keeps its size. */
    public record Settings(double aspect, int maxShort, int fps, boolean high) {}

    private static ReplayExporter current;

    private final VideoSink sink;
    private final Path file;
    private final int fps;
    private final int frames;
    private final boolean pauseOnLostFocus;
    private final boolean vsync = Minecraft.getInstance().options.enableVsync().get();
    private final ReplayFrames.Reader reader = new ReplayFrames.Reader();
    private final long started = System.nanoTime();
    private int frame;
    private int inFlight;
    private int settle = 10;
    private int waited;
    private float partial;
    private boolean capture;
    private boolean finishing;

    private ReplayExporter(Path file, Settings settings, int frames) {
        this.file = file;
        this.fps = settings.fps();
        this.frames = frames;
        this.sink = new VideoSink(file, ownFfmpeg(), settings.aspect(), settings.maxShort(), settings.fps(), settings.high());
        this.pauseOnLostFocus = Minecraft.getInstance().options.pauseOnLostFocus;
    }

    public static ReplayExporter current() {
        return current;
    }

    public static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("vanta-exports");
    }

    public static String encoderName() {
        return VideoSink.encoderName(ownFfmpeg());
    }

    private static Path ownFfmpeg() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config/vanta");
    }

    public static boolean start(Settings settings) {
        ReplayPlayer player = ReplayPlayer.get();
        if (current != null || !player.active()) return false;
        try {
            Files.createDirectories(folder());
        } catch (IOException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not create the export folder");
            return false;
        }
        String name = player.info().name().replaceAll("[^\\p{L}\\p{N} ._-]", "_");
        Path file = folder().resolve(name + ".mp4");
        for (int i = 2; Files.exists(file); i++) file = folder().resolve(name + " " + i + ".mp4");
        int frames = Math.max(1, (int) Math.ceil(player.project().duration() / 20.0 * settings.fps()));
        player.prepareExport();
        current = new ReplayExporter(file, settings, frames);
        Minecraft.getInstance().options.pauseOnLostFocus = false;
        // Waiting for the monitor would hold the export to its refresh rate.
        Minecraft.getInstance().options.enableVsync().set(false);
        return true;
    }

    public Path file() {
        return file;
    }

    public float progress() {
        return frame / (float) frames;
    }

    public int frame() {
        return frame;
    }

    public int frames() {
        return frames;
    }

    public void cancel() {
        sink.abort();
        end();
    }

    public boolean finishing() {
        return finishing;
    }

    /** Video frames finished per second so far. */
    public double speed() {
        return frame / Math.max(0.5, (System.nanoTime() - started) / 1e9);
    }

    private void end() {
        reader.close();
        Minecraft.getInstance().options.enableVsync().set(vsync);
        Minecraft.getInstance().options.pauseOnLostFocus = pauseOnLostFocus;
        current = null;
        ReplayPlayer.get().finishExport();
    }

    public float partial() {
        return partial;
    }

    /** Called once per rendered frame in place of the clock: returns how many ticks to run. */
    public int advance() {
        capture = false;
        ReplayPlayer player = ReplayPlayer.get();
        Minecraft client = Minecraft.getInstance();
        if (!player.active()) {
            cancel();
            return 0;
        }
        if (sink.failure() != null) {
            VantaNotificationManager.error("Vanta Replay", "Export failed: " + sink.failure());
            cancel();
            return 0;
        }
        if (finishing) {
            if (sink.done()) {
                VantaNotificationManager.success("Vanta Replay", "Saved " + file.getFileName());
                ReplayPlayer.get().exported(file);
                end();
            }
            return 0;
        }
        if (frame >= frames) {
            if (inFlight == 0) {
                sink.finish();
                finishing = true;
            }
            return 0;
        }
        if (inFlight >= 4 || sink.full(inFlight + 1)) {
            // The encoder is behind: drawing more frames now would only take time away from it.
            java.util.concurrent.locks.LockSupport.parkNanos(500_000);
            return 0;
        }
        if (settle > 0) {
            // After a jump, wait for the terrain to be built before filming it.
            if ((client.level != null && client.levelRenderer.hasRenderedAllSections()) || ++waited > 600) settle--;
            return 0;
        }
        ReplayProject.At at = player.project().locate(frame * 20.0 / fps);
        int floor = (int) at.tick();
        int need = floor + 1 - player.position();
        if (at.clip() != player.clipIndex() || need < 0 || need > 10) {
            if (player.jump(at.clip(), floor)) {
                settle = 4;
                waited = 0;
                return 0;
            }
            need = floor + 1 - player.position();
        }
        need = Math.max(0, Math.min(need, player.length() - player.position()));
        player.exportTo(player.position() + need);
        partial = (float) (at.tick() - floor);
        capture = true;
        return need;
    }

    /** Called when the world has been drawn and the interface has not. */
    public void capture(RenderTarget target) {
        if (!capture) return;
        capture = false;
        inFlight++;
        frame++;
        int width = target.width;
        int height = target.height;
        reader.read(target, sink.array(width * height * 4), pixels -> {
            inFlight--;
            sink.add(pixels, width, height);
        });
    }
}
