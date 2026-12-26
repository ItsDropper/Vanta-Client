package name.vantaclient.client.hudpack;

import name.vantaclient.api.hud.VantaHudElement;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.feature.HudEditorFeature;
import name.vantaclient.client.hud.HudText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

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

    static TextHud tps() {
        return new TextHud("tps", "Server TPS", 0.28f, () -> {
            double tps = TickRate.current();
            return tps < 0 ? "TPS  --" : String.format(Locale.ROOT, "TPS  %.1f", tps);
        });
    }

    static TextHud memory() {
        return new TextHud("memory", "Memory", 0.32f, () -> {
            Runtime runtime = Runtime.getRuntime();
            long used = (runtime.totalMemory() - runtime.freeMemory()) >> 20;
            return "RAM  " + used + " / " + (runtime.maxMemory() >> 20) + " MB";
        });
    }

    static TextHud biome() {
        return new TextHud("biome", "Biome", 0.36f, () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.level == null) return "BIOME  Plains";
            return "BIOME  " + client.level.getBiome(client.player.blockPosition()).unwrapKey()
                    .map(key -> title(key.identifier().getPath()))
                    .orElse("Unknown");
        });
    }

    static TextHud combo() {
        return new TextHud("combo", "Combo", 0.40f, () -> "COMBO  " + CombatTracker.combo());
    }

    static TextHud reach() {
        return new TextHud("reach", "Reach", 0.44f, () -> {
            double reach = CombatTracker.reach();
            return reach < 0 ? "REACH  --" : String.format(Locale.ROOT, "REACH  %.2f", reach);
        });
    }

    static TextHud itemCount() {
        return new TextHud("item_count", "Held item total", 0.48f, () -> {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null || player.getMainHandItem().isEmpty()) return "TOTAL  0";
            ItemStack held = player.getMainHandItem();
            int total = 0;
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (ItemStack.isSameItem(stack, held)) total += stack.getCount();
            }
            return "TOTAL  " + total;
        });
    }

    private static String title(String path) {
        StringBuilder name = new StringBuilder(path.length());
        for (String word : path.split("_")) {
            if (word.isEmpty()) continue;
            if (!name.isEmpty()) name.append(' ');
            name.append(Character.toUpperCase(word.charAt(0))).append(word, 1, word.length());
        }
        return name.toString();
    }

    @Override public String id() { return id; }

    @Override public String displayName() { return displayName; }

    @Override public int getWidth() { return Math.max(1, HudText.width(text.get())); }

    @Override public int getHeight() { return Minecraft.getInstance().font.lineHeight; }

    @Override public void render(GuiGraphicsExtractor graphics) {
        String line = text.get();
        HudText.draw(graphics, line, 0, 0, id.equals("tps") ? HudText.byValue(line, 15, 20) : HudText.INK);
    }

    @Override public boolean isEnabled() {
        if (!id.equals("combo") && !id.equals("reach")) return true;
        return !VantaClientPreferences.get().hudStyle("mod." + VantaHudPack.MOD_ID + "." + id).hideWhenIdle
                || HudEditorFeature.INSTANCE.isEnabled()
                || CombatTracker.fighting();
    }

    @Override public float initialX() { return 0.04f; }

    @Override public float initialY() { return initialY; }
}
