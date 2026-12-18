package name.vantaclient.client.hudpack;

import name.vantaclient.api.hud.VantaHudElement;
import name.vantaclient.client.hud.HudText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Supplier;

/** A single line of text HUD in Vanta's HUD style. */
final class TextHud implements VantaHudElement {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private final String id;
    private final String displayName;
    private final float initialY;
    private final Supplier<String> text;

    private TextHud(String id, String displayName, float initialY, Supplier<String> text) {
        this.id = id;
        this.displayName = displayName;
        this.initialY = initialY;
        this.text = text;
    }

    static TextHud coordinates() {
        return new TextHud("coordinates", "Coordinates", 0.12f, () -> {
            LocalPlayer player = Minecraft.getInstance().player;
            return player == null ? "XYZ  0  64  0"
                    : "XYZ  " + player.getBlockX() + "  " + player.getBlockY() + "  " + player.getBlockZ();
        });
    }

    static TextHud direction() {
        return new TextHud("direction", "Direction", 0.16f, () -> {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) return "FACING  North";
            String name = player.getDirection().getName();
            return "FACING  " + name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
        });
    }

    static TextHud speed() {
        return new TextHud("speed", "Speed", 0.20f, new Supplier<>() {
            private float smoothed;

            @Override
            public String get() {
                LocalPlayer player = Minecraft.getInstance().player;
                if (player == null) return "SPEED  0.0 b/s";
                double perTick = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
                smoothed += ((float) (perTick * 20.0) - smoothed) * 0.15f;
                return String.format(Locale.ROOT, "SPEED  %.1f b/s", smoothed);
            }
        });
    }

    static TextHud clock() {
        return new TextHud("clock", "Clock", 0.24f, new Supplier<>() {
            private long lastSecond = Long.MIN_VALUE;
            private String cached = "";

            @Override
            public String get() {
                long second = System.currentTimeMillis() / 1000L;
                if (second != lastSecond) {
                    lastSecond = second;
                    cached = "TIME  " + LocalTime.now().format(CLOCK);
                }
                return cached;
            }
        });
    }

    @Override public String id() { return id; }

    @Override public String displayName() { return displayName; }

    @Override public int getWidth() { return Math.max(1, HudText.width(text.get())); }

    @Override public int getHeight() { return Minecraft.getInstance().font.lineHeight; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        HudText.draw(graphics, text.get(), 0, 0, 0xFFF6F4EE);
    }

    @Override public float initialX() { return 0.04f; }

    @Override public float initialY() { return initialY; }
}
