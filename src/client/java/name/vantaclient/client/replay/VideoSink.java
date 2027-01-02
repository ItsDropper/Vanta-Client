package name.vantaclient.client.replay;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Queue;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Turns rendered frames into an MP4 on its own thread, with the fastest encoder the computer has. */
final class VideoSink {
    private record Frame(byte[] pixels, int width, int height) {}

    private static final Frame END = new Frame(null, 0, 0);
    private static final int WAITING = 6;

    private final Path file;
    private final Path ownFfmpeg;
    private final double aspect;
    private final int maxShort;
    private final int fps;
    private final boolean high;
    private final BlockingQueue<Frame> queue = new ArrayBlockingQueue<>(WAITING + 2);
    /** Frames are megabytes each, so their arrays go round instead of being made anew. */
    private final Queue<byte[]> spare = new ConcurrentLinkedQueue<>();
    private volatile boolean aborted;
    private volatile boolean done;
    private volatile String failure;

    VideoSink(Path file, Path ownFfmpeg, double aspect, int maxShort, int fps, boolean high) {
        this.file = file;
        this.ownFfmpeg = ownFfmpeg;
        this.aspect = aspect;
        this.maxShort = maxShort;
        this.fps = fps;
        this.high = high;
        Thread thread = new Thread(this::run, "Vanta Replay export");
        thread.setDaemon(true);
        thread.start();
    }

    static String encoderName(Path ownFfmpeg) {
        Path ffmpeg = FfmpegVideoEncoder.find(ownFfmpeg);
        if (ffmpeg != null && ffmpeg.startsWith(ownFfmpeg)) return "ffmpeg";
        if (WindowsVideoEncoder.supported()) return "Windows encoder";
        return ffmpeg != null ? "ffmpeg" : "Built-in encoder (slower)";
    }

    boolean full(int coming) {
        return queue.size() + coming > WAITING;
    }

    byte[] array(int length) {
        byte[] array;
        while ((array = spare.poll()) != null) {
            if (array.length == length) return array;
        }
        return new byte[length];
    }

    void add(byte[] pixels, int width, int height) {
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
        VideoEncoder encoder = null;
        boolean complete = false;
        try {
            VideoFrames.Size size = null;
            byte[] picture = null;
            while (true) {
                Frame frame = queue.take();
                if (frame == END || aborted) break;
                if (encoder == null) {
                    size = VideoFrames.output(frame.width(), frame.height(), aspect, maxShort);
                    picture = new byte[size.bytes()];
                    encoder = open(new VideoEncoder.Format(size.width(), size.height(), fps, high));
                }
                VideoFrames.convert(frame.pixels(), frame.width(), frame.height(), true, picture, size);
                spare.offer(frame.pixels());
                encoder.write(picture);
            }
            if (encoder != null && !aborted) {
                encoder.finish();
                complete = true;
            }
        } catch (Exception | LinkageError | OutOfMemoryError broken) {
            broken.printStackTrace();
            failure = broken.getMessage() == null ? broken.getClass().getSimpleName() : broken.getMessage();
        } finally {
            if (!complete) {
                try {
                    if (encoder != null) encoder.abort();
                    Files.deleteIfExists(file);
                } catch (IOException | RuntimeException leftover) {
                    System.err.println("[Vanta Replay] Could not remove the unfinished video: " + leftover);
                }
            }
            done = true;
        }
    }

    private VideoEncoder open(VideoEncoder.Format format) throws IOException {
        Path ffmpeg = FfmpegVideoEncoder.find(ownFfmpeg);
        boolean chosen = ffmpeg != null && ffmpeg.startsWith(ownFfmpeg);
        if (!chosen && WindowsVideoEncoder.supported()) {
            try {
                return new WindowsVideoEncoder(file, format);
            } catch (IOException | LinkageError unavailable) {
                System.err.println("[Vanta Replay] Windows encoder unavailable: " + unavailable);
            }
        }
        return ffmpeg != null ? new FfmpegVideoEncoder(ffmpeg, file, format) : new JavaVideoEncoder(file, format);
    }
}
