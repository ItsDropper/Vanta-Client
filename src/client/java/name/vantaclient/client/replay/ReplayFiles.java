package name.vantaclient.client.replay;

import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import java.util.zip.ZipException;

/**
 * A replay on disk: a folder holding {@code replay.properties}, {@code markers.tsv}, an optional
 * {@code camera.tsv} and numbered segments. Every segment starts with a snapshot of the world, so any
 * segment can be played without the ones before it, and a cut-off segment only loses its own tail.
 */
public final class ReplayFiles {
    private static final int MAGIC = 0x56525031; // "VRP1"
    private static final int MAX_FRAME = 16 * 1024 * 1024;

    /** One recorded packet. Snapshot frames rebuild the world and take no replay time. */
    public record Frame(int tick, boolean snapshot, byte[] data) {}

    public record Marker(int tick, String kind, String label) {}

    /** {@code ticks} is the playable length from the first segment; {@code start} is where playback opens. */
    public record Info(Path folder, String name, long created, int ticks, int start, String version, String server,
                       boolean favorite, boolean complete, long bytes) {}

    /**
     * A segment's place in its recording, carried in the file name so that seeking needs no index.
     * {@code newWorld} means it does not continue from the one before (join or dimension change).
     */
    public record Segment(Path file, int index, int startTick, boolean newWorld) {
        public static String name(int index, int startTick, boolean newWorld) {
            return String.format("seg-%05d-%09d%s.vrs", index, startTick, newWorld ? "w" : "");
        }
    }

    private ReplayFiles() {}

    public static List<Segment> segments(Path folder) throws IOException {
        List<Segment> segments = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.toList()) {
                String[] parts = file.getFileName().toString().split("[-.]");
                if (parts.length != 4 || !parts[0].equals("seg") || !parts[3].equals("vrs")) continue;
                boolean world = parts[2].endsWith("w");
                try {
                    segments.add(new Segment(file, Integer.parseInt(parts[1]),
                            Integer.parseInt(world ? parts[2].substring(0, parts[2].length() - 1) : parts[2]), world));
                } catch (NumberFormatException foreign) {
                    // Not one of ours.
                }
            }
        }
        segments.sort((x, y) -> Integer.compare(x.index(), y.index()));
        return segments;
    }

    public static DataOutputStream openSegment(Path file) throws IOException {
        var raw = new BufferedOutputStream(Files.newOutputStream(file), 1 << 16);
        var out = new DataOutputStream(new DeflaterOutputStream(raw, new Deflater(Deflater.BEST_SPEED), 1 << 14, true) {
            @Override
            public void close() throws IOException {
                try {
                    super.close();
                } finally {
                    def.end(); // a supplied deflater is not freed by the stream
                }
            }
        });
        out.writeInt(MAGIC);
        return out;
    }

    public static void writeFrame(DataOutputStream out, Frame frame) throws IOException {
        out.writeInt(frame.tick());
        out.writeBoolean(frame.snapshot());
        out.writeInt(frame.data().length);
        out.write(frame.data());
    }

    /** Reads every whole frame; a segment cut off by a crash simply ends early. */
    public static List<Frame> readSegment(Path file) throws IOException {
        List<Frame> frames = new ArrayList<>();
        try (InputStream raw = Files.newInputStream(file);
             DataInputStream in = new DataInputStream(new InflaterInputStream(raw))) {
            if (in.readInt() != MAGIC) throw new IOException("Not a replay segment: " + file.getFileName());
            while (true) {
                int tick = in.readInt();
                boolean snapshot = in.readBoolean();
                int length = in.readInt();
                if (length < 0 || length > MAX_FRAME) break;
                byte[] data = new byte[length];
                in.readFully(data);
                frames.add(new Frame(tick, snapshot, data));
            }
        } catch (EOFException | ZipException truncated) {
            // Everything before the cut is good.
        }
        return frames;
    }

    public static void writeInfo(Info info) throws IOException {
        Properties p = new Properties();
        p.setProperty("name", info.name());
        p.setProperty("created", Long.toString(info.created()));
        p.setProperty("ticks", Integer.toString(info.ticks()));
        p.setProperty("start", Integer.toString(info.start()));
        p.setProperty("version", info.version());
        p.setProperty("server", info.server());
        p.setProperty("favorite", Boolean.toString(info.favorite()));
        p.setProperty("complete", Boolean.toString(info.complete()));
        Path temp = info.folder().resolve("replay.properties.tmp");
        try (Writer w = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
            p.store(w, "Vanta replay");
        }
        Files.move(temp, info.folder().resolve("replay.properties"), StandardCopyOption.REPLACE_EXISTING);
    }

    public static Info readInfo(Path folder) throws IOException {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(folder.resolve("replay.properties"), StandardCharsets.UTF_8)) {
            p.load(r);
        }
        long bytes = 0;
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.toList()) bytes += Files.size(file);
        }
        return new Info(folder, p.getProperty("name", folder.getFileName().toString()),
                number(p.getProperty("created"), 0L), (int) number(p.getProperty("ticks"), 0L),
                (int) number(p.getProperty("start"), 0L),
                p.getProperty("version", "?"), p.getProperty("server", ""),
                Boolean.parseBoolean(p.getProperty("favorite")), Boolean.parseBoolean(p.getProperty("complete")), bytes);
    }

    private static long number(String text, long fallback) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException bad) {
            return fallback;
        }
    }

    /** All replays under {@code root}, newest first. Unreadable folders are left alone and skipped. */
    public static List<Info> list(Path root) {
        List<Info> found = new ArrayList<>();
        if (!Files.isDirectory(root)) return found;
        try (Stream<Path> folders = Files.list(root)) {
            for (Path folder : folders.toList()) {
                try {
                    if (Files.isRegularFile(folder.resolve("replay.properties"))) found.add(readInfo(folder));
                } catch (IOException ignored) {
                    // Skipped.
                }
            }
        } catch (IOException ignored) {
            // An unreadable root lists as empty.
        }
        found.sort((a, b) -> Long.compare(b.created(), a.created()));
        return found;
    }

    public static List<Marker> readMarkers(Path folder) {
        List<Marker> markers = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(folder.resolve("markers.tsv"), StandardCharsets.UTF_8)) {
                String[] parts = line.split("\t", 3);
                if (parts.length == 3) markers.add(new Marker((int) number(parts[0], 0L), parts[1], parts[2]));
            }
        } catch (IOException none) {
            // No markers yet.
        }
        return markers;
    }

    public static void writeMarkers(Path folder, List<Marker> markers) throws IOException {
        List<String> lines = new ArrayList<>();
        for (Marker m : markers) {
            lines.add(m.tick() + "\t" + m.kind() + "\t" + m.label().replace('\t', ' ').replace('\n', ' '));
        }
        Files.write(folder.resolve("markers.tsv"), lines, StandardCharsets.UTF_8);
    }

    public static void delete(Path folder) throws IOException {
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException failure) throws IOException {
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /** Closes off a recording that the game never finished, using what reached the disk. */
    public static Info recover(Info info) throws IOException {
        List<Segment> parts = segments(info.folder());
        int ticks = 0;
        for (int i = parts.size() - 1; i >= 0; i--) {
            List<Frame> frames = readSegment(parts.get(i).file());
            if (frames.isEmpty()) continue;
            ticks = frames.get(frames.size() - 1).tick() - parts.get(0).startTick();
            break;
        }
        Info done = new Info(info.folder(), info.name(), info.created(), Math.max(0, ticks), info.start(),
                info.version(), info.server(), info.favorite(), true, info.bytes());
        writeInfo(done);
        return done;
    }
}
