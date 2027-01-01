package name.vantaclient.client.util;

import java.util.List;

/** The named colors modules offer. */
public final class Palette {
    public static final List<String> NAMES = List.of(
            "White", "Black", "Red", "Orange", "Yellow", "Lime", "Cyan", "Blue", "Purple", "Pink", "Rainbow");

    private Palette() {}

    /** The color with full alpha; an unknown name is white. */
    public static int rgb(String name) {
        return switch (name == null ? "" : name) {
            case "Black" -> 0xFF000000;
            case "Red" -> 0xFFFF4D4D;
            case "Orange" -> 0xFFFF9A2E;
            case "Yellow" -> 0xFFFFE14D;
            case "Lime" -> 0xFF6DFF5C;
            case "Cyan" -> 0xFF3FE6FF;
            case "Blue" -> 0xFF4D7CFF;
            case "Purple" -> 0xFFA76BFF;
            case "Pink" -> 0xFFFF6FC4;
            case "Rainbow" -> 0xFF000000 | (java.awt.Color.HSBtoRGB(
                    (System.currentTimeMillis() % 4000L) / 4000.0f, 0.75f, 1.0f) & 0xFFFFFF);
            default -> 0xFFFFFFFF;
        };
    }

    public static int withAlpha(int argb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (argb & 0xFFFFFF);
    }
}
