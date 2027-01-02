package name.vantaclient.client.replay;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Encodes through an ffmpeg the computer already has. */
final class FfmpegVideoEncoder implements VideoEncoder {
    private final Process process;
    private final OutputStream input;
    private final Path log;

    FfmpegVideoEncoder(Path ffmpeg, Path file, Format format) throws IOException {
        log = file.resolveSibling("ffmpeg.log");
        String colours = VideoFrames.highDefinition(format.height()) ? "bt709" : "smpte170m";
        process = new ProcessBuilder(ffmpeg.toString(), "-y", "-f", "rawvideo", "-pix_fmt", "nv12", "-s",
                format.width() + "x" + format.height(), "-r", Integer.toString(format.fps()), "-color_range", "tv",
                "-colorspace", colours, "-i", "-", "-c:v", "libx264", "-preset", "veryfast", "-crf",
                format.high() ? "16" : "20", "-pix_fmt", "yuv420p", "-color_range", "tv", "-colorspace", colours,
                "-color_primaries", colours, "-color_trc", colours, "-movflags", "+faststart", file.toString())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        input = process.getOutputStream();
    }

    /** ffmpeg from {@code own}, or from the system's PATH; null when there is none. */
    static Path find(Path own) {
        String binary = System.getProperty("os.name", "").startsWith("Windows") ? "ffmpeg.exe" : "ffmpeg";
        List<Path> places = new ArrayList<>();
        places.add(own);
        for (String part : System.getenv().getOrDefault("PATH", "").split(java.io.File.pathSeparator)) {
            if (part.isEmpty()) continue;
            try {
                places.add(Path.of(part));
            } catch (InvalidPathException ignored) {
                // A broken PATH entry is not ours to fix.
            }
        }
        for (Path place : places) {
            Path found = place.resolve(binary);
            if (Files.isRegularFile(found) && Files.isExecutable(found)) return found;
        }
        return null;
    }

    @Override
    public void write(byte[] nv12) throws IOException {
        input.write(nv12);
    }

    @Override
    public void finish() throws IOException {
        input.close();
        try {
            if (process.waitFor() != 0) throw new IOException("ffmpeg failed, see " + log);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void abort() {
        process.destroyForcibly();
        try {
            // The unfinished file can only be deleted once ffmpeg has let go of it.
            process.waitFor(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
