package name.vantaclient.client.replay;

import net.minecraft.client.Minecraft;
import org.jcodec.api.SequenceEncoder;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.common.io.SeekableByteChannel;
import org.jcodec.common.model.ColorSpace;
import org.jcodec.common.model.Picture;
import org.jcodec.common.model.Rational;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * Writes frames to an MP4 on its own thread: through ffmpeg when the computer has it (smaller files,
 * much faster), otherwise through the encoder that ships with the client.
 */
final class VideoSink {
    private record Frame(int[] pixels, int width, int height) {}

    private static final Frame END = new Frame(null, 0, 0);

    private interface Encoder {
        void write(int[] pixels) throws IOException;

        void close() throws IOException;
    }

    private final Path file;
    private final double aspect;
    private final int maxShort;
    private final int fps;
    private final boolean high;
    private final Path ffmpeg = findFfmpeg();
    private final BlockingQueue<Frame> queue = new ArrayBlockingQueue<>(8);
    private final Thread thread;
    private volatile boolean aborted;
    private volatile boolean done;
    private volatile String failure;

    VideoSink(Path file, double aspect, int maxShort, int fps, boolean high) {
        this.file = file;
        this.aspect = aspect;
        this.maxShort = maxShort;
        this.fps = fps;
        this.high = high;
        thread = new Thread(this::run, "Vanta Replay export");
        thread.setDaemon(true);
        thread.start();
    }

    static String encoderName() {
        return findFfmpeg() != null ? "ffmpeg" : "Built-in encoder";
    }

    /** ffmpeg from config/vanta, or from the system's PATH; null when there is none. */
    static Path findFfmpeg() {
        String binary = System.getProperty("os.name", "").startsWith("Windows") ? "ffmpeg.exe" : "ffmpeg";
        List<Path> places = new ArrayList<>();
        places.add(Minecraft.getInstance().gameDirectory.toPath().resolve("config/vanta"));
        for (String part : System.getenv().getOrDefault("PATH", "").split(java.io.File.pathSeparator)) {
            if (part.isEmpty()) continue;
            try {
                places.add(Path.of(part));
            } catch (java.nio.file.InvalidPathException ignored) {
                // A broken PATH entry is not ours to fix.
            }
        }
        for (Path place : places) {
            Path found = place.resolve(binary);
            if (Files.isRegularFile(found) && Files.isExecutable(found)) return found;
        }
        return null;
    }

    boolean full(int coming) {
        return queue.remainingCapacity() <= coming;
    }

    void add(int[] pixels, int width, int height) {
        if (failure == null && !aborted && !queue.offer(new Frame(pixels, width, height))) {
            failure = "The encoder fell behind";
        }
    }

    /** No more frames; {@link #done()} turns true once the file is complete. */
    void finish() {
        if (!queue.offer(END)) failure = "The encoder fell behind";
    }

    void abort() {
        aborted = true;
        queue.clear();
        queue.offer(END);
    }

    boolean done() {
        return done;
    }

    String failure() {
        return failure;
    }

    private void run() {
        Encoder encoder = null;
        VideoFrames.Size size = null;
        try {
            while (true) {
                Frame frame = queue.take();
                if (frame == END || aborted) break;
                if (encoder == null) {
                    size = VideoFrames.output(frame.width(), frame.height(), aspect, maxShort);
                    encoder = ffmpeg != null ? ffmpeg(size) : builtIn(size);
                }
                int[] out = new int[size.width() * size.height()];
                VideoFrames.fit(frame.pixels(), frame.width(), frame.height(), out, size);
                encoder.write(out);
            }
            if (encoder != null) encoder.close();
            if (aborted) Files.deleteIfExists(file);
        } catch (Exception | OutOfMemoryError broken) {
            broken.printStackTrace();
            failure = broken.getMessage() == null ? broken.getClass().getSimpleName() : broken.getMessage();
        } finally {
            done = true;
        }
    }

    private Encoder ffmpeg(VideoFrames.Size size) throws IOException {
        Path log = file.resolveSibling("ffmpeg.log");
        Process process = new ProcessBuilder(ffmpeg.toString(), "-y", "-f", "rawvideo", "-pix_fmt", "bgra", "-s",
                size.width() + "x" + size.height(), "-r", Integer.toString(fps), "-i", "-", "-c:v", "libx264",
                "-preset", "medium", "-crf", high ? "17" : "23", "-pix_fmt", "yuv420p", "-movflags", "+faststart",
                file.toString()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        OutputStream input = process.getOutputStream();
        ByteBuffer bytes = ByteBuffer.allocate(size.width() * size.height() * 4).order(ByteOrder.LITTLE_ENDIAN);
        return new Encoder() {
            @Override
            public void write(int[] pixels) throws IOException {
                bytes.clear();
                bytes.asIntBuffer().put(pixels);
                input.write(bytes.array());
            }

            @Override
            public void close() throws IOException {
                input.close();
                try {
                    if (process.waitFor() != 0 && !aborted) throw new IOException("ffmpeg failed, see " + log);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        };
    }

    private Encoder builtIn(VideoFrames.Size size) throws IOException {
        SeekableByteChannel channel = NIOUtils.writableChannel(file.toFile());
        SequenceEncoder encoder = SequenceEncoder.createWithFps(channel, Rational.R(fps, 1));
        Picture picture = Picture.create(size.width(), size.height(), ColorSpace.RGB);
        return new Encoder() {
            @Override
            public void write(int[] pixels) throws IOException {
                byte[] plane = picture.getPlaneData(0);
                for (int i = 0; i < pixels.length; i++) {
                    plane[i * 3] = (byte) ((pixels[i] >> 16 & 0xFF) - 128);
                    plane[i * 3 + 1] = (byte) ((pixels[i] >> 8 & 0xFF) - 128);
                    plane[i * 3 + 2] = (byte) ((pixels[i] & 0xFF) - 128);
                }
                encoder.encodeNativeFrame(picture);
            }

            @Override
            public void close() throws IOException {
                try (channel) {
                    if (!aborted) encoder.finish();
                }
            }
        };
    }
}
