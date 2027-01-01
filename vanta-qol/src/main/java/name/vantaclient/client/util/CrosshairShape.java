package name.vantaclient.client.util;

import java.util.List;

/** The custom crosshair: a small square grid of on and off pixels. */
public final class CrosshairShape {
    public static final int SIZE = 15;
    private static final int MID = SIZE / 2;

    public static final List<String> PRESETS = List.of("Plus", "Gap", "Dot", "Circle", "T shape", "Square", "X", "Chevron");

    private CrosshairShape() {}

    public static String preset(String name) {
        StringBuilder out = new StringBuilder(SIZE * SIZE);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int dx = x - MID;
                int dy = y - MID;
                int ax = Math.abs(dx);
                int ay = Math.abs(dy);
                boolean on = switch (name) {
                    case "Gap" -> (dx == 0 && ay >= 2 && ay <= 5) || (dy == 0 && ax >= 2 && ax <= 5);
                    case "Dot" -> ax <= 1 && ay <= 1;
                    case "Circle" -> Math.round(Math.sqrt(dx * dx + dy * dy)) == 5 || (dx == 0 && dy == 0);
                    case "T shape" -> (dx == 0 && dy >= 2 && dy <= 5) || (dy == 0 && ax >= 2 && ax <= 5);
                    case "Square" -> Math.max(ax, ay) == 4 || (dx == 0 && dy == 0);
                    case "X" -> ax == ay && ax >= 2 && ax <= 4;
                    case "Chevron" -> dy == ax && ax <= 4;
                    default -> (dx == 0 && ay <= 4) || (dy == 0 && ax <= 4);
                };
                out.append(on ? '1' : '0');
            }
        }
        return out.toString();
    }

    /** A stored value made safe to draw: anything of the wrong length falls back to the plus shape. */
    public static String sanitize(String pixels) {
        return pixels != null && pixels.length() == SIZE * SIZE ? pixels : preset("Plus");
    }

    public static String flip(String pixels, int index) {
        char[] out = sanitize(pixels).toCharArray();
        out[index] = out[index] == '1' ? '0' : '1';
        return new String(out);
    }
}
