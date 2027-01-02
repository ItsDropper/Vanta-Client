package name.vantaclient.client.replay;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

/**
 * One edit of a recording: the clips that make up the video, in order, and the changes made to its
 * world. The recording itself is never touched.
 */
public final class ReplayProject {
    public static final float[] SPEEDS = {0.1f, 0.25f, 0.5f, 1, 2, 4};
    private static final int SHORTEST = 4;
    private static final int HISTORY = 200;

    /** How a clip is filmed. */
    public enum Cam {
        FOLLOW("Follow", "Stays with the player"),
        ORBIT("Orbit", "Circles the player"),
        POV("First person", "What the player saw"),
        SHOT("Still", "Stands where you put it"),
        PATH("Path", "Flies between your keys");

        public final String label;
        public final String about;

        Cam(String label, String about) {
            this.label = label;
            this.about = about;
        }

        /** Whether this camera is about one player. */
        public boolean films() {
            return this == FOLLOW || this == ORBIT || this == POV;
        }
    }

    /** Where a following or circling camera sits: turned from the player's back, tilted, and how far. */
    public record Rig(float yaw, float pitch, float distance) {
        public static final Rig DEFAULT = new Rig(0, 14, 4.5f);

        public Rig {
            yaw = ((yaw + 180) % 360 + 360) % 360 - 180;
            pitch = Math.max(-80, Math.min(88, pitch));
            distance = Math.max(1, Math.min(40, distance));
        }
    }

    /** A still camera's place. */
    public record Shot(double x, double y, double z, float yaw, float pitch, float fov) {}

    /** The recording between ticks {@code in} and {@code out}, played at {@code speed}. */
    public record Clip(int in, int out, float speed, Cam cam, UUID target, Shot shot, Rig rig) {
        /** Length in the finished video, in ticks. */
        public double length() {
            return (out - in) / (double) speed;
        }

        public Clip span(int from, int to) {
            return new Clip(from, to, speed, cam, target, shot, rig);
        }

        public Clip speed(float value) {
            return new Clip(in, out, value, cam, target, shot, rig);
        }

        public Clip camera(Cam value) {
            return new Clip(in, out, speed, value, target, shot, rig);
        }

        public Clip target(UUID value) {
            return new Clip(in, out, speed, cam, value, shot, rig);
        }

        public Clip shot(Shot value) {
            return new Clip(in, out, speed, cam, target, value, rig);
        }

        public Clip rig(Rig value) {
            return new Clip(in, out, speed, cam, target, shot, value);
        }

        /** This clip filmed the way another one is. */
        public Clip filmedLike(Clip other) {
            return new Clip(in, out, speed, other.cam, other.target, other.shot, other.rig);
        }

        boolean sameView(Clip other) {
            return cam == other.cam && java.util.Objects.equals(target, other.target)
                    && java.util.Objects.equals(shot, other.shot) && rig.equals(other.rig);
        }
    }

    /** A change to the replayed world, in force from tick {@code from}. */
    public sealed interface Change {
        int from();
    }

    public record BlockChange(int from, long pos, int state) implements Change {}

    public record Hidden(int from, UUID entity) implements Change {}

    /** A player who was not there: a copy of a recorded one, or anyone by account name. */
    public record Actor(int from, UUID id, String name, UUID copyOf, double x, double y, double z, float yaw,
            boolean sneaking, List<String> items) implements Change {}

    /** Where a moment of the finished video falls: which clip, and which tick of the recording. */
    public record At(int clip, double tick) {}

    private record State(List<Clip> clips, List<Change> changes) {}

    private final int length;
    private final List<Clip> clips = new ArrayList<>();
    private final List<Change> changes = new ArrayList<>();
    private final Deque<State> undo = new ArrayDeque<>();
    private final Deque<State> redo = new ArrayDeque<>();

    public ReplayProject(int length, int start) {
        this.length = Math.max(SHORTEST, length);
        clips.add(new Clip(Math.max(0, Math.min(start, this.length - SHORTEST)), this.length, 1, Cam.FOLLOW, null,
                null, Rig.DEFAULT));
    }

    public List<Clip> clips() {
        return clips;
    }

    public List<Change> changes() {
        return changes;
    }

    public double duration() {
        double total = 0;
        for (Clip clip : clips) total += clip.length();
        return total;
    }

    /** The video time at which a clip begins. */
    public double startOf(int index) {
        double at = 0;
        for (int i = 0; i < index && i < clips.size(); i++) at += clips.get(i).length();
        return at;
    }

    public At locate(double time) {
        double at = 0;
        for (int i = 0; i < clips.size(); i++) {
            Clip clip = clips.get(i);
            if (time < at + clip.length() || i == clips.size() - 1) {
                double tick = clip.in() + (time - at) * clip.speed();
                return new At(i, Math.max(clip.in(), Math.min(clip.out(), tick)));
            }
            at += clip.length();
        }
        return new At(0, 0);
    }

    /** Call before a change the user can take back. */
    public void remember() {
        undo.push(new State(List.copyOf(clips), List.copyOf(changes)));
        while (undo.size() > HISTORY) undo.removeLast();
        redo.clear();
    }

    public boolean undo() {
        return swap(undo, redo);
    }

    public boolean redo() {
        return swap(redo, undo);
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    private boolean swap(Deque<State> from, Deque<State> to) {
        if (from.isEmpty()) return false;
        to.push(new State(List.copyOf(clips), List.copyOf(changes)));
        State state = from.pop();
        clips.clear();
        clips.addAll(state.clips());
        changes.clear();
        changes.addAll(state.changes());
        return true;
    }

    /** Cuts the clip under the video time in two. */
    public boolean split(double time) {
        At at = locate(time);
        Clip clip = clips.get(at.clip());
        int tick = (int) Math.round(at.tick());
        if (tick - clip.in() < SHORTEST || clip.out() - tick < SHORTEST) return false;
        remember();
        clips.set(at.clip(), clip.span(clip.in(), tick));
        clips.add(at.clip() + 1, clip.span(tick, clip.out()));
        return true;
    }

    public boolean delete(int index) {
        if (clips.size() < 2 || index < 0 || index >= clips.size()) return false;
        remember();
        clips.remove(index);
        return true;
    }

    public boolean duplicate(int index) {
        if (index < 0 || index >= clips.size()) return false;
        remember();
        clips.add(index + 1, clips.get(index));
        return true;
    }

    public boolean move(int index, int by) {
        int to = index + by;
        if (index < 0 || index >= clips.size() || to < 0 || to >= clips.size()) return false;
        remember();
        clips.add(to, clips.remove(index));
        return true;
    }

    /** Takes a clip out and puts it back so that it ends up at {@code to}. */
    public boolean reorder(int index, int to) {
        return index != to && move(index, to - index);
    }

    /** Moves one end of a clip. The caller calls {@link #remember()} once, when the drag starts. */
    public void trim(int index, boolean start, int tick) {
        Clip clip = clips.get(index);
        clips.set(index, start ? clip.span(Math.max(0, Math.min(tick, clip.out() - SHORTEST)), clip.out())
                : clip.span(clip.in(), Math.min(length, Math.max(tick, clip.in() + SHORTEST))));
    }

    public void set(int index, Clip clip) {
        remember();
        clips.set(index, clip);
    }

    /** Changes a clip without a new undo step, for the middle of a drag that began with {@link #remember()}. */
    public void adjust(int index, Clip clip) {
        clips.set(index, clip);
    }

    /** Films every clip the way one of them is filmed. */
    public void filmAllLike(int index) {
        remember();
        Clip model = clips.get(index);
        clips.replaceAll(clip -> clip.filmedLike(model));
    }

    public void add(Change change) {
        remember();
        changes.add(change);
    }

    // ---- saved beside the recording ------------------------------------------------------------

    public void save(Path folder) throws IOException {
        List<String> lines = new ArrayList<>();
        for (Clip c : clips) {
            Shot s = c.shot();
            lines.add(String.join("\t", "clip", "" + c.in(), "" + c.out(), "" + c.speed(), c.cam().name(),
                    text(c.target()), s == null ? "-" : s.x() + "," + s.y() + "," + s.z() + "," + s.yaw() + ","
                            + s.pitch() + "," + s.fov(),
                    c.rig().yaw() + "," + c.rig().pitch() + "," + c.rig().distance()));
        }
        for (Change change : changes) {
            lines.add(switch (change) {
                case BlockChange b -> String.join("\t", "block", "" + b.from(), "" + b.pos(), "" + b.state());
                case Hidden h -> String.join("\t", "hide", "" + h.from(), "" + h.entity());
                case Actor a -> String.join("\t", "actor", "" + a.from(), "" + a.id(), a.name(), text(a.copyOf()),
                        "" + a.x(), "" + a.y(), "" + a.z(), "" + a.yaw(), "" + a.sneaking(),
                        String.join(",", a.items()));
            });
        }
        Path temporary = folder.resolve("project.tmp");
        Files.write(temporary, lines, StandardCharsets.UTF_8);
        Files.move(temporary, folder.resolve("project.tsv"), StandardCopyOption.REPLACE_EXISTING);
    }

    private static String text(UUID id) {
        return id == null ? "-" : id.toString();
    }

    private static UUID id(String text) {
        return text.equals("-") ? null : UUID.fromString(text);
    }

    /** The saved edit of a recording, or a fresh one. Lines that cannot be read are left out. */
    public static ReplayProject load(Path folder, int length, int start) {
        ReplayProject project = new ReplayProject(length, start);
        Path file = folder.resolve("project.tsv");
        if (!Files.exists(file)) return project;
        List<Clip> clips = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] p = line.split("\t", -1);
                try {
                    switch (p[0]) {
                        case "clip" -> {
                            Shot shot = null;
                            if (!p[6].equals("-")) {
                                String[] s = p[6].split(",");
                                shot = new Shot(Double.parseDouble(s[0]), Double.parseDouble(s[1]),
                                        Double.parseDouble(s[2]), Float.parseFloat(s[3]), Float.parseFloat(s[4]),
                                        Float.parseFloat(s[5]));
                            }
                            // Edits from before cameras could be turned have no such column.
                            Rig rig = Rig.DEFAULT;
                            if (p.length > 7) {
                                String[] r = p[7].split(",");
                                rig = new Rig(Float.parseFloat(r[0]), Float.parseFloat(r[1]), Float.parseFloat(r[2]));
                            }
                            Cam cam = Cam.valueOf(p[4]);
                            if (cam == Cam.SHOT && shot == null) cam = Cam.FOLLOW;
                            int in = Math.max(0, Integer.parseInt(p[1]));
                            int out = Math.min(project.length, Integer.parseInt(p[2]));
                            if (out > in) {
                                clips.add(new Clip(in, out, Float.parseFloat(p[3]), cam, id(p[5]), shot, rig));
                            }
                        }
                        case "block" -> project.changes.add(new BlockChange(Integer.parseInt(p[1]),
                                Long.parseLong(p[2]), Integer.parseInt(p[3])));
                        case "hide" -> project.changes.add(new Hidden(Integer.parseInt(p[1]), UUID.fromString(p[2])));
                        case "actor" -> project.changes.add(new Actor(Integer.parseInt(p[1]), UUID.fromString(p[2]),
                                p[3], id(p[4]), Double.parseDouble(p[5]), Double.parseDouble(p[6]),
                                Double.parseDouble(p[7]), Float.parseFloat(p[8]), Boolean.parseBoolean(p[9]),
                                p[10].isEmpty() ? List.of() : List.of(p[10].split(",", -1))));
                        default -> {
                        }
                    }
                } catch (RuntimeException damaged) {
                    // One bad line loses one edit, not the project.
                }
            }
        } catch (IOException unreadable) {
            return project;
        }
        if (!clips.isEmpty()) {
            project.clips.clear();
            project.clips.addAll(clips);
        }
        return project;
    }
}
