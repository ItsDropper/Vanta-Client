package name.vantaclient.client.replay;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/** Camera keyframes over replay ticks, joined by a Catmull-Rom (cubic Hermite) spline or straight lines. */
public final class CameraPath {
    public record Key(double x, double y, double z, float yaw, float pitch, float fov) {}

    private final TreeMap<Integer, Key> keys = new TreeMap<>();
    private boolean smooth = true;

    public TreeMap<Integer, Key> keys() {
        return keys;
    }

    public boolean smooth() {
        return smooth;
    }

    public void setSmooth(boolean value) {
        smooth = value;
    }

    /** The camera at a (possibly fractional) tick, or null when there are no keys. */
    public Key sample(double tick) {
        if (keys.isEmpty()) return null;
        var before = keys.floorEntry((int) Math.floor(tick));
        if (before == null) return keys.firstEntry().getValue();
        var after = keys.higherEntry(before.getKey());
        if (after == null) return before.getValue();
        int t1 = before.getKey();
        int t2 = after.getKey();
        var prior = keys.lowerEntry(t1);
        var next = keys.higherEntry(t2);
        int t0 = prior == null ? t1 : prior.getKey();
        int t3 = next == null ? t2 : next.getKey();
        Key a = before.getValue();
        Key b = after.getValue();
        Key p = prior == null ? a : prior.getValue();
        Key n = next == null ? b : next.getValue();
        double u = Math.max(0, Math.min(1, (tick - t1) / (t2 - t1)));

        // Angles are unwrapped around the segment start so a turn takes the short way.
        double y1 = a.yaw();
        double y0 = near(p.yaw(), y1);
        double y2 = near(b.yaw(), y1);
        double y3 = near(n.yaw(), y2);
        return new Key(
                blend(p.x(), a.x(), b.x(), n.x(), t0, t1, t2, t3, u),
                blend(p.y(), a.y(), b.y(), n.y(), t0, t1, t2, t3, u),
                blend(p.z(), a.z(), b.z(), n.z(), t0, t1, t2, t3, u),
                (float) blend(y0, y1, y2, y3, t0, t1, t2, t3, u),
                (float) Math.max(-90, Math.min(90, blend(p.pitch(), a.pitch(), b.pitch(), n.pitch(), t0, t1, t2, t3, u))),
                (float) Math.max(10, Math.min(150, blend(p.fov(), a.fov(), b.fov(), n.fov(), t0, t1, t2, t3, u))));
    }

    private static double near(double angle, double reference) {
        double d = (angle - reference) % 360.0;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return reference + d;
    }

    /** Hermite blend with tangents scaled for uneven key spacing. */
    private double blend(double p0, double p1, double p2, double p3, int t0, int t1, int t2, int t3, double u) {
        if (!smooth) return p1 + (p2 - p1) * u;
        double span = t2 - t1;
        double m1 = t2 == t0 ? 0 : (p2 - p0) / (t2 - t0) * span;
        double m2 = t3 == t1 ? 0 : (p3 - p1) / (t3 - t1) * span;
        double u2 = u * u;
        double u3 = u2 * u;
        return (2 * u3 - 3 * u2 + 1) * p1 + (u3 - 2 * u2 + u) * m1
                + (-2 * u3 + 3 * u2) * p2 + (u3 - u2) * m2;
    }

    public void save(Path folder) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(smooth ? "smooth" : "linear");
        keys.forEach((tick, k) -> lines.add(String.format(Locale.ROOT, "%d %.4f %.4f %.4f %.3f %.3f %.2f",
                tick, k.x(), k.y(), k.z(), k.yaw(), k.pitch(), k.fov())));
        Files.write(folder.resolve("camera.tsv"), lines, StandardCharsets.UTF_8);
    }

    public static CameraPath load(Path folder) {
        CameraPath path = new CameraPath();
        try {
            for (String line : Files.readAllLines(folder.resolve("camera.tsv"), StandardCharsets.UTF_8)) {
                String[] p = line.trim().split(" ");
                if (p.length == 1) {
                    path.smooth = !p[0].equals("linear");
                } else if (p.length == 7) {
                    path.keys.put(Integer.parseInt(p[0]), new Key(Double.parseDouble(p[1]), Double.parseDouble(p[2]),
                            Double.parseDouble(p[3]), Float.parseFloat(p[4]), Float.parseFloat(p[5]),
                            Float.parseFloat(p[6])));
                }
            }
        } catch (IOException | NumberFormatException damaged) {
            // A missing or damaged path starts empty.
        }
        return path;
    }
}
