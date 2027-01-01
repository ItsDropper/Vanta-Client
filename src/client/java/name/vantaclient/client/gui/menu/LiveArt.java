package name.vantaclient.client.gui.menu;

import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.feature.*;
import name.vantaclient.client.gui.VantaText;
import name.vantaclient.client.gui.VantaText.Weight;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.hud.CpsHudElement;
import name.vantaclient.client.hud.DebugHudElement;
import name.vantaclient.client.hud.FpsHudElement;
import name.vantaclient.client.hud.HudPaint;
import name.vantaclient.client.hud.PerformanceHudElement;
import name.vantaclient.client.hud.PingHudElement;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.hudeditor.HudManager;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * The moving picture on a mod tile. HUD mods show their real HUD with live values; mods that change
 * what you see show a small drawing of the effect at its current setting. Everything is drawn on the
 * vector surface, so it stays inside the tile.
 */
final class LiveArt {
    private static final Map<String, byte[]> TEXTURES = new HashMap<>();
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private LiveArt() {}

    static boolean supports(Feature f) {
        return Vg.surface() && (elementType(f) != null || f == ArmorHudFeature.INSTANCE
                || f == PotionEffectsFeature.INSTANCE || f == TotemCounterFeature.INSTANCE
                || f == KeystrokesFeature.INSTANCE || f == VanillaHudFeature.INSTANCE
                || f == SaturationFeature.INSTANCE || f == ZoomFeature.INSTANCE || f == LowFireFeature.INSTANCE
                || f == GroundFireHeightFeature.INSTANCE || f == FullbrightFeature.INSTANCE
                || f == MotionBlurFeature.INSTANCE || f == NoExplosionEffectsFeature.INSTANCE
                || f == NametagUtilsFeature.INSTANCE || f == ChatTimestampsFeature.INSTANCE
                || f == ChatToolsFeature.INSTANCE || f == OgAnimationsFeature.INSTANCE
                || f == LowShieldFeature.INSTANCE || f == ItemSizeFeature.INSTANCE
                || f == TotemPopFeature.INSTANCE || f == HitColorFeature.INSTANCE
                || f == ClearWeatherFeature.INSTANCE || f == CooldownHudFeature.INSTANCE
                || f == CustomSkyFeature.INSTANCE
                || f == PopCounterFeature.INSTANCE || f == FreelookFeature.INSTANCE
                || f == name.vantaclient.client.feature.CrosshairFeature.INSTANCE
                || f == name.vantaclient.client.feature.BlockHighlightFeature.INSTANCE
                || f == name.vantaclient.client.feature.HitboxFeature.INSTANCE
                || f == name.vantaclient.client.feature.DamageTintFeature.INSTANCE
                || f == name.vantaclient.client.feature.TntTimerFeature.INSTANCE
                || f == name.vantaclient.client.feature.NowPlayingFeature.INSTANCE
                || f == name.vantaclient.client.feature.DurabilityWarningFeature.INSTANCE
                || f == name.vantaclient.client.feature.WavyCapeFeature.INSTANCE
                || f == name.vantaclient.client.feature.ReplayFeature.INSTANCE);
    }

    private static Class<? extends HudElement> elementType(Feature f) {
        if (f == FpsHudFeature.INSTANCE) return FpsHudElement.class;
        if (f == PingHudFeature.INSTANCE) return PingHudElement.class;
        if (f == CpsHudFeature.INSTANCE) return CpsHudElement.class;
        if (f == DebugHudFeature.INSTANCE) return DebugHudElement.class;
        if (f == PerformanceOptimizerFeature.INSTANCE) return PerformanceHudElement.class;
        return null;
    }

    /** Draws the preview for {@code f} inside the given box. Call only when {@link #supports} is true. */
    static void draw(GuiGraphicsExtractor g, Feature f, int x, int y, int w, int h, int hue) {
        double time = VantaClientPreferences.get().animations
                ? (System.nanoTime() % 3_600_000_000_000L) / 1.0e9 : 0.9;
        MenuTheme.fill(g, x, y, w, h, 10, 0xD9090A0C);
        Vg.scissor(g, x + 1, y + 1, x + w - 1, y + h - 1);
        try {
            int cx = x + w / 2;
            int cy = y + h / 2;
            Class<? extends HudElement> type = elementType(f);
            if (type != null) hud(g, type, x, y, w, h);
            else if (f == KeystrokesFeature.INSTANCE) keys(g, cx, y + 5, time, hue);
            else if (f == ArmorHudFeature.INSTANCE) armor(g, cx, cy);
            else if (f == PotionEffectsFeature.INSTANCE) potions(g, x, y, w, time);
            else if (f == TotemCounterFeature.INSTANCE) totems(g, cx, cy);
            else if (f == VanillaHudFeature.INSTANCE) hotbar(g, cx, cy, time);
            else if (f == SaturationFeature.INSTANCE) saturation(g, cx, cy, time);
            else if (f == ZoomFeature.INSTANCE) zoom(g, x, y, w, h, time);
            else if (f == LowFireFeature.INSTANCE) fire(g, x, y, w, h, DropperUtilsConfig.get().lowFireHeight, time, false);
            else if (f == GroundFireHeightFeature.INSTANCE) fire(g, x, y, w, h, DropperUtilsConfig.get().groundFireHeight, time, true);
            else if (f == FullbrightFeature.INSTANCE) fullbright(g, x, y, w, h, time);
            else if (f == MotionBlurFeature.INSTANCE) blur(g, x, cy, w, time, hue);
            else if (f == NoExplosionEffectsFeature.INSTANCE) explosion(g, cx, cy, time);
            else if (f == NametagUtilsFeature.INSTANCE) nametag(g, cx, y, h);
            else if (f == ChatTimestampsFeature.INSTANCE) chat(g, x, y, true, time, hue);
            else if (f == ChatToolsFeature.INSTANCE) chat(g, x, y, false, time, hue);
            else if (f == OgAnimationsFeature.INSTANCE) swing(g, cx, y + h - 10, time);
            else if (f == LowShieldFeature.INSTANCE) shield(g, cx, y, h, time);
            else if (f == ItemSizeFeature.INSTANCE) heldItem(g, cx, y, h, time);
            else if (f == TotemPopFeature.INSTANCE) totemPop(g, cx, cy, time);
            else if (f == HitColorFeature.INSTANCE) hitColor(g, cx, cy, time);
            else if (f == ClearWeatherFeature.INSTANCE) weather(g, x, y, w, h, time);
            else if (f == CustomSkyFeature.INSTANCE) customSky(g, x, y, w, h, time);
            else if (f == CooldownHudFeature.INSTANCE) cooldowns(g, cx, cy, time);
            else if (f == PopCounterFeature.INSTANCE) popCounter(g, cx, cy, time);
            else if (f == FreelookFeature.INSTANCE) freelook(g, cx, cy, time, hue);
            else if (f == name.vantaclient.client.feature.CrosshairFeature.INSTANCE) crosshairArt(g, cx, cy, time);
            else if (f == name.vantaclient.client.feature.BlockHighlightFeature.INSTANCE) blockHighlightArt(g, cx, cy, time);
            else if (f == name.vantaclient.client.feature.HitboxFeature.INSTANCE) hitboxArt(g, cx, cy, time);
            else if (f == name.vantaclient.client.feature.DamageTintFeature.INSTANCE) damageTintArt(g, cx, cy, time);
            else if (f == name.vantaclient.client.feature.TntTimerFeature.INSTANCE) tntTimerArt(g, cx, cy, time);
            else if (f == name.vantaclient.client.feature.NowPlayingFeature.INSTANCE) nowPlayingArt(g, cx, cy, time);
            else if (f == name.vantaclient.client.feature.DurabilityWarningFeature.INSTANCE) durabilityWarningArt(g, cx, cy, time);
            else if (f == name.vantaclient.client.feature.WavyCapeFeature.INSTANCE) wavyCapeArt(g, cx, cy, time);
            else if (f == name.vantaclient.client.feature.ReplayFeature.INSTANCE) replayArt(g, cx, cy, time, hue);
        } finally {
            Vg.scissorEnd(g);
        }
    }

    private static void hud(GuiGraphicsExtractor g, Class<? extends HudElement> type, int x, int y, int w, int h) {
        for (HudElement element : HudManager.getElements()) {
            if (!type.isInstance(element)) continue;
            float width = Math.max(1, element.getWidth());
            float height = Math.max(1, element.getHeight());
            float fit = Math.min(1.5f, Math.min((w - 10) / width, (h - 8) / height));
            boolean previous = HudPaint.inline(true);
            try {
                element.renderPreview(g, x + (w - width * fit) / 2.0f, y + (h - height * fit) / 2.0f, fit);
            } finally {
                HudPaint.inline(previous);
            }
            return;
        }
    }

    private static void label(GuiGraphicsExtractor g, String text, float cx, float cy, float size, int color) {
        VantaText.drawCentered(g, text, cx, cy, size, color, Weight.MEDIUM);
    }

    /** A game texture from the player's own resources, or nothing when the path does not exist. */
    private static void texture(GuiGraphicsExtractor g, String path, int x, int y, int size) {
        sprite(g, "minecraft:textures/" + path + ".png", x, y, size, size);
    }

    /** A sprite of the game's own HUD, so resource packs show here too. */
    private static void hudSprite(GuiGraphicsExtractor g, String name, int x, int y, int w, int h) {
        sprite(g, "minecraft:textures/gui/sprites/hud/" + name + ".png", x, y, w, h);
    }

    private static void sprite(GuiGraphicsExtractor g, String id, int x, int y, int w, int h) {
        byte[] png = TEXTURES.computeIfAbsent(id, LiveArt::read);
        if (png.length > 0) Vg.imagePng(g, "live/" + id, png, x, y, w, h);
    }

    private static byte[] read(String id) {
        var resource = Minecraft.getInstance().getResourceManager().getResource(Identifier.parse(id));
        if (resource.isEmpty()) return new byte[0];
        try (InputStream in = resource.get().open()) {
            return in.readAllBytes();
        } catch (IOException e) {
            return new byte[0];
        }
    }

    /** Shows the movement keys being held right now; with none held it walks through them. */
    private static void keys(GuiGraphicsExtractor g, int cx, int top, double time, int hue) {
        String[] labels = {"W", "A", "S", "D", "LMB", "RMB"};
        int[][] box = {{-7, 0, 14}, {-23, 16, 14}, {-7, 16, 14}, {9, 16, 14}, {-23, 32, 22}, {1, 32, 22}};
        var options = Minecraft.getInstance().options;
        // An open screen releases the game's key mappings, so the keyboard is asked directly.
        boolean[] held = {isHeld(options.keyUp), isHeld(options.keyLeft), isHeld(options.keyDown),
                isHeld(options.keyRight), false, false};
        boolean any = held[0] || held[1] || held[2] || held[3];
        int step = (int) (time * 2.5) % labels.length;
        for (int i = 0; i < labels.length; i++) {
            boolean down = any ? held[i] : i == step;
            MenuTheme.fill(g, cx + box[i][0], top + box[i][1], box[i][2], 14, 3, down ? hue : 0xFF232428);
            label(g, labels[i], cx + box[i][0] + box[i][2] / 2.0f, top + box[i][1] + 7, 7, 0xFFFFFFFF);
        }
    }

    private static boolean isHeld(KeyMapping mapping) {
        String name = mapping.saveString();
        if (name.startsWith("key.mouse")) return false;
        int code = InputConstants.getKey(name).getValue();
        return code > 0 && InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), code);
    }

    private static void armor(GuiGraphicsExtractor g, int cx, int cy) {
        var player = Minecraft.getInstance().player;
        String[] sample = {"diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots"};
        float[] sampleLeft = {0.92f, 0.71f, 0.55f, 0.2f};
        for (int i = 0; i < 4; i++) {
            ItemStack worn = player == null ? ItemStack.EMPTY : player.getItemBySlot(ARMOR[i]);
            String name = sample[i];
            float left = sampleLeft[i];
            if (player != null) {
                if (worn.isEmpty()) continue;
                name = BuiltInRegistries.ITEM.getKey(worn.getItem()).getPath();
                left = worn.getMaxDamage() <= 0 ? 1.0f : 1.0f - (float) worn.getDamageValue() / worn.getMaxDamage();
            }
            int x = cx - 47 + i * 24;
            texture(g, "item/" + name, x, cy - 14, 20);
            MenuTheme.fill(g, x + 1, cy + 10, 18, 3, 1, 0xFF232428);
            MenuTheme.fill(g, x + 1, cy + 10, Math.max(2, Math.round(18 * left)), 3, 1,
                    left > 0.5f ? 0xFF6EE97A : left > 0.25f ? 0xFFFFD866 : 0xFFFF6B68);
        }
    }

    /** The player's first two effects, or two examples when none are active. */
    private static void potions(GuiGraphicsExtractor g, int x, int y, int w, double time) {
        String[] icons = {"speed", "strength"};
        String[] names = {"Speed II", "Strength"};
        int[] total = {90, 45};
        int[] left = {1 + Math.floorMod(total[0] - (int) time, total[0]),
                1 + Math.floorMod(total[1] - (int) time, total[1])};
        int rows = 2;
        var player = Minecraft.getInstance().player;
        if (player != null && !player.getActiveEffects().isEmpty()) {
            rows = 0;
            for (var effect : player.getActiveEffects()) {
                if (rows == 2) break;
                icons[rows] = effect.getEffect().unwrapKey().map(key -> key.identifier().getPath()).orElse("speed");
                names[rows] = effect.getEffect().value().getDisplayName().getString();
                left[rows] = effect.isInfiniteDuration() ? -1 : effect.getDuration() / 20;
                total[rows] = Math.max(1, left[rows]);
                rows++;
            }
        }
        for (int i = 0; i < rows; i++) {
            int top = y + 8 + i * 25;
            texture(g, "mob_effect/" + icons[i], x + 12, top, 18);
            VantaText.draw(g, names[i], x + 36, top + 4, 8, 0xFFF6F4EE, Weight.MEDIUM);
            String remaining = left[i] < 0 ? "--:--" : "%d:%02d".formatted(left[i] / 60, left[i] % 60);
            VantaText.draw(g, remaining, x + 36, top + 14, 8, 0xFFAAAAAA, Weight.MEDIUM);
            int bar = left[i] < 0 ? w - 24 : (w - 24) * left[i] / total[i];
            MenuTheme.fill(g, x + 12, top + 20, Math.max(2, bar), 2, 1, 0xFF8CB8FF);
        }
    }

    private static void totems(GuiGraphicsExtractor g, int cx, int cy) {
        var player = Minecraft.getInstance().player;
        int count = player == null ? 3 : player.getInventory().countItem(Items.TOTEM_OF_UNDYING);
        texture(g, "item/totem_of_undying", cx - 24, cy - 14, 28);
        VantaText.draw(g, Integer.toString(count), cx + 10, cy, 16, 0xFF00FF00, Weight.BOLD);
    }

    private static void hotbar(GuiGraphicsExtractor g, int cx, int cy, double time) {
        int width = 136;
        int left = cx - width / 2;
        for (int i = 0; i < 10; i++) {
            int x = left + i * 6;
            hudSprite(g, "heart/container", x, cy - 16, 7, 7);
            hudSprite(g, "heart/full", x, cy - 16, 7, 7);
            int food = left + width - i * 6 - 7;
            hudSprite(g, "food_empty", food, cy - 16, 7, 7);
            hudSprite(g, "food_full", food, cy - 16, 7, 7);
        }
        hudSprite(g, "experience_bar_background", left, cy - 6, width, 4);
        hudSprite(g, "hotbar", left, cy, width, 16);
        int selected = (int) (time * 1.5) % 9;
        hudSprite(g, "hotbar_selection", left - 1 + Math.round(selected * 15.0f), cy - 1, 18, 17);
    }

    /** The hunger bar with the mod's own saturation icons on top, laid out as it is in game. */
    private static void saturation(GuiGraphicsExtractor g, int cx, int cy, double time) {
        var player = Minecraft.getInstance().player;
        int food = player == null ? 20 : player.getFoodData().getFoodLevel();
        // Without a world there is no saturation to read, so the icons fill and empty as an example.
        float level = player == null ? (float) (12 + 7 * Math.sin(time * 1.2))
                : player.getFoodData().getSaturationLevel();
        int size = 14;
        int step = 12;
        int right = cx + (step * 9 + size) / 2;
        int top = cy - size / 2;
        for (int i = 0; i < 10; i++) {
            int x = right - i * step - size;
            hudSprite(g, "food_empty", x, top, size, size);
            if (i * 2 + 1 < food) hudSprite(g, "food_full", x, top, size, size);
            else if (i * 2 + 1 == food) hudSprite(g, "food_half", x, top, size, size);
        }
        for (int i = 0; i < 10; i++) {
            int filled = SaturationFeature.fillWidth(level, i);
            if (filled == 0) break;
            int x = right - i * step - size;
            Vg.scissorPush(g, x + size - Math.round(size * filled / 9.0f), top, x + size, top + size);
            sprite(g, "dropperutils:textures/gui/saturation.png", x, top, size, size);
            Vg.scissorPop();
        }
    }

    private static void landscape(GuiGraphicsExtractor g, int x, int y, int w, int h, float scale, int sky, int ground) {
        float cx = x + w / 2.0f;
        float horizon = y + h * 0.62f;
        MenuTheme.fill(g, x, y, w, h, 10, sky);
        MenuTheme.fill(g, x, Math.round(horizon), w, y + h - Math.round(horizon), 0, ground);
        int[][] trees = {{-34, 14}, {-12, 8}, {2, 18}, {30, 11}, {48, 15}};
        for (int[] tree : trees) {
            int left = Math.round(cx + (tree[0] - 4) * scale);
            int height = Math.round(tree[1] * scale);
            MenuTheme.fill(g, left, Math.round(horizon) - height, Math.round(8 * scale), height, 2,
                    MenuTheme.mix(ground, 0xFF000000, 0.35f));
        }
    }

    private static void zoom(GuiGraphicsExtractor g, int x, int y, int w, int h, double time) {
        // Ease in, hold, ease out, the way holding the key feels.
        float t = (float) Math.max(0, Math.min(1, Math.sin(time * 1.6) * 1.8 + 0.5));
        float most = 70.0f / Math.max(10, DropperUtilsConfig.get().zoomFov);
        landscape(g, x, y, w, h, 1.0f + (most - 1.0f) * t, 0xFF5B86C4, 0xFF3F7D3A);
        label(g, Math.round(70 - (70 - DropperUtilsConfig.get().zoomFov) * t) + " FOV", x + w - 26, y + 10, 8, 0xFFFFFFFF);
    }

    private static void fire(GuiGraphicsExtractor g, int x, int y, int w, int h, float amount, double time, boolean ground) {
        float height = Math.max(0.1f, Math.min(1.0f, amount));
        int base = y + h - (ground ? 10 : 0);
        if (ground) {
            for (int left = x; left < x + w; left += 16) texture(g, "block/netherrack", left, base, 16);
        }
        String id = "minecraft:textures/block/fire_0.png";
        int frames = frames(TEXTURES.computeIfAbsent(id, LiveArt::read));
        int size = 44;
        // Ground fire gets shorter; the first-person overlay keeps its shape and sinks out of view.
        int tall = ground ? Math.max(4, Math.round(size * height)) : size;
        int top = ground ? base - tall : base - Math.round(size * height);
        for (int i = 0; i < 3; i++) {
            int left = x + w / 2 - size * 3 / 2 + i * size;
            int frame = (int) (time * 20 + i * 7) % frames;
            Vg.scissor(g, left, top, left + size, Math.min(base, top + tall));
            sprite(g, id, left, top - frame * tall, size, tall * frames);
            Vg.scissorEnd(g);
        }
        label(g, Math.round(amount * 100) + "%", x + w - 18, y + 9, 8, 0xFFFFFFFF);
    }

    /** How many square frames an animation strip holds, read from the size in its PNG header. */
    private static int frames(byte[] png) {
        if (png.length < 24) return 1;
        var header = java.nio.ByteBuffer.wrap(png);
        return Math.max(1, header.getInt(20) / Math.max(1, header.getInt(16)));
    }

    private static void fullbright(GuiGraphicsExtractor g, int x, int y, int w, int h, double time) {
        float brightness = Math.max(0, Math.min(1, DropperUtilsConfig.get().fullbrightBrightness / 100.0f));
        landscape(g, x, y, w, h, 1.0f, 0xFF5B86C4, 0xFF3F7D3A);
        // A night that the light wipes away from left to right.
        float sweep = (float) ((time * 0.45) % 1.6);
        int lit = x + Math.round(w * Math.min(1.0f, sweep));
        if (lit < x + w) MenuTheme.fill(g, lit, y, x + w - lit, h, 0, 0xE6050608);
        MenuTheme.fill(g, x, y, lit - x, h, 0, MenuTheme.alpha(0xFF050608, Math.round(160 * (1 - brightness))));
    }

    private static void blur(GuiGraphicsExtractor g, int x, int cy, int w, double time, int hue) {
        float position = (float) (0.5 + 0.38 * Math.sin(time * 2.4));
        float speed = (float) Math.cos(time * 2.4);
        float strength = Math.max(0.15f, Math.min(1, DropperUtilsConfig.get().motionBlurAmount / 70.0f));
        for (int i = 6; i >= 0; i--) {
            int left = x + Math.round(w * position - speed * i * 5) - 9;
            MenuTheme.fill(g, left, cy - 9, 18, 18, 5,
                    MenuTheme.alpha(hue, i == 0 ? 255 : Math.round(150 * strength * (1 - i / 7.0f))));
        }
    }

    private static void explosion(GuiGraphicsExtractor g, int cx, int cy, double time) {
        float t = (float) ((time * 0.8) % 1.0);
        // The blast this mod removes, struck out.
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            int px = cx + (int) Math.round(Math.cos(angle) * (6 + 26 * t));
            int py = cy + (int) Math.round(Math.sin(angle) * (4 + 20 * t));
            MenuTheme.dot(g, px, py, Math.max(2, Math.round(10 * (1 - t))),
                    MenuTheme.alpha(0xFFFFA23F, Math.round(200 * (1 - t))));
        }
        for (int i = -22; i <= 22; i += 2) MenuTheme.fill(g, cx + i, cy - i * 2 / 3, 3, 3, 1, 0xFFE5646E);
    }

    private static void nametag(GuiGraphicsExtractor g, int cx, int y, int h) {
        float scale = Math.max(0.5f, Math.min(2.0f, DropperUtilsConfig.get().nametagScale));
        String name = Minecraft.getInstance().getUser().getName();
        float size = 8 * scale;
        int width = VantaText.width(name, size, Weight.MEDIUM) + 10;
        int height = Math.round(size + 6);
        MenuTheme.fill(g, cx - width / 2, y + 6, width, height, 3, 0xA0000000);
        label(g, name, cx, y + 6 + height / 2.0f, size, 0xFFFFFFFF);
        int head = y + 10 + height;
        MenuTheme.fill(g, cx - 8, head, 16, 16, 2, 0xFF8B6B4A);
        MenuTheme.fill(g, cx - 11, head + 17, 22, h, 2, 0xFF3B6EA8);
    }

    private static void chat(GuiGraphicsExtractor g, int x, int y, boolean stamps, double time, int hue) {
        String[] lines = {"Steve: gg", "Alex: trade?", "Steve: at spawn"};
        String stamp = stamps ? "[" + LocalTime.now().format(CLOCK) + "] " : "";
        int match = (int) (time / 1.2) % lines.length;
        for (int i = 0; i < lines.length; i++) {
            int top = y + 7 + i * 16;
            if (!stamps && i == match) MenuTheme.fill(g, x + 5, top - 1, 100, 14, 3, MenuTheme.alpha(hue, 90));
            VantaText.draw(g, stamp + lines[i], x + 9, top + 6, 8, 0xFFF6F4EE, Weight.MEDIUM);
        }
    }

    /** The shield slides from where the game holds it to where this mod does. */
    private static void shield(GuiGraphicsExtractor g, int cx, int y, int h, double time) {
        float t = (float) Math.max(0, Math.min(1, Math.sin(time * 1.6) * 1.8 + 0.5));
        int drop = Math.round(t * 24 * DropperUtilsConfig.get().lowShieldAmount / 100.0f);
        int top = y + h - 46 + drop;
        MenuTheme.fill(g, cx + 6, top, 30, 48, 6, 0xFF8A8F98);
        MenuTheme.fill(g, cx + 9, top + 3, 24, 42, 4, 0xFF7A5A36);
        MenuTheme.fill(g, cx + 19, top + 8, 4, 32, 1, 0xFF8A8F98);
    }

    private static void heldItem(GuiGraphicsExtractor g, int cx, int y, int h, double time) {
        var config = DropperUtilsConfig.get();
        float t = (float) Math.max(0, Math.min(1, Math.sin(time * 1.6) * 1.8 + 0.5));
        int size = Math.max(8, Math.round(36 * (1 + (config.itemScale / 100.0f - 1) * t)));
        int lift = Math.round(config.itemHeight * 0.3f * t);
        texture(g, "item/diamond_sword", cx - size / 2, y + h - size - 8 - lift, size);
    }

    private static void totemPop(GuiGraphicsExtractor g, int cx, int cy, double time) {
        float t = (float) ((time * 0.6) % 1.0);
        int size = Math.round((18 + 34 * (float) Math.sin(t * Math.PI))
                * DropperUtilsConfig.get().totemPopScale / 100.0f);
        if (size > 2) texture(g, "item/totem_of_undying", cx - size / 2, cy - size / 2, size);
        label(g, DropperUtilsConfig.get().totemPopScale + "%", cx + 40, cy - 20, 8, 0xFFFFFFFF);
    }

    private static void hitColor(GuiGraphicsExtractor g, int cx, int cy, double time) {
        var config = DropperUtilsConfig.get();
        int tint = name.vantaclient.client.util.HitTint.rgb(config.hitColorName);
        boolean hit = (time * 1.4) % 1.0 < 0.45;
        float amount = hit ? config.hitColorStrength / 100.0f : 0.0f;
        // A player seen from the front, flashing the way a hit looks.
        MenuTheme.fill(g, cx - 8, cy - 24, 16, 16, 2, MenuTheme.mix(0xFF8B6B4A, tint, amount));
        MenuTheme.fill(g, cx - 16, cy - 7, 32, 20, 2, MenuTheme.mix(0xFF3B6EA8, tint, amount));
        MenuTheme.fill(g, cx - 8, cy + 14, 16, 14, 2, MenuTheme.mix(0xFF34405C, tint, amount));
    }

    /** A painted night sky sliding over the land. */
    private static void customSky(GuiGraphicsExtractor g, int x, int y, int w, int h, double time) {
        MenuTheme.gradient(g, x, y, w, h, 10, 0xFF1B1446, 0xFF6B3A8C);
        for (int i = 0; i < 26; i++) {
            int sx = x + 4 + (int) Math.floorMod((long) (i * 47 + time * (6 + i % 4)), Math.max(1, w - 8));
            int sy = y + 4 + i * 29 % Math.max(1, h * 3 / 5);
            int size = i % 7 == 0 ? 3 : 2;
            MenuTheme.fill(g, sx, sy, size, size, 1, i % 5 == 0 ? 0xFFFFE8B0 : 0xFFE8ECFF);
        }
        int horizon = y + h * 7 / 10;
        MenuTheme.fill(g, x, horizon, w, y + h - horizon, 10, 0xFF1F3A2A);
    }

    private static void weather(GuiGraphicsExtractor g, int x, int y, int w, int h, double time) {
        landscape(g, x, y, w, h, 1.0f, 0xFF5B86C4, 0xFF3F7D3A);
        // Rain that the mod wipes away from left to right.
        float sweep = (float) ((time * 0.4) % 1.5);
        int clear = x + Math.round(w * Math.min(1.0f, sweep));
        if (clear >= x + w) return;
        MenuTheme.fill(g, clear, y, x + w - clear, h, 0, 0x99333A45);
        for (int i = 0; i < 28; i++) {
            int left = x + Math.floorMod(i * 37, Math.max(1, w));
            if (left < clear) continue;
            int top = y + Math.floorMod(i * 23 + (int) (time * 90), Math.max(1, h));
            MenuTheme.fill(g, left, top, 1, 7, 0, 0xB0A9C8FF);
        }
    }

    private static void cooldowns(GuiGraphicsExtractor g, int cx, int cy, double time) {
        String[] icons = {"ender_pearl", "wind_charge"};
        float[] length = {1.0f, 0.5f};
        for (int i = 0; i < 2; i++) {
            float left = length[i] - (float) (time % length[i]);
            int x = cx - 34 + i * 42;
            texture(g, "item/" + icons[i], x + 3, cy - 18, 20);
            MenuTheme.fill(g, x + 1, cy + 6, Math.max(1, Math.round(24 * left / length[i])), 3, 1, 0xFFF6F4EE);
            label(g, String.format(java.util.Locale.ROOT, "%.1fs", left), x + 13, cy + 18, 8, 0xFFFFFFFF);
        }
    }

    private static void crosshairArt(GuiGraphicsExtractor g, int cx, int cy, double time) {
        var config = DropperUtilsConfig.get();
        String pixels = name.vantaclient.client.util.CrosshairShape.sanitize(config.crosshairPixels);
        int color = name.vantaclient.client.util.Palette.rgb(config.crosshairColor);
        for (int i = 0; i < pixels.length(); i++) {
            if (pixels.charAt(i) != '1') continue;
            MenuTheme.fill(g, cx - 22 + i % 15 * 3, cy - 22 + i / 15 * 3, 3, 3, 0, color);
        }
    }

    private static void blockHighlightArt(GuiGraphicsExtractor g, int cx, int cy, double time) {
        int color = name.vantaclient.client.util.Palette.rgb(DropperUtilsConfig.get().blockHighlightColor);
        MenuTheme.fill(g, cx - 20, cy - 20, 40, 40, 2, 0xFF6E5034);
        MenuTheme.fill(g, cx - 20, cy - 20, 40, 10, 2, 0xFF5E9C3C);
        float glow = 0.5f + 0.5f * (float) Math.sin(time * 3.0);
        MenuTheme.fill(g, cx - 20, cy - 20, 40, 40, 2, (Math.round(20 + 40 * glow) << 24) | (color & 0xFFFFFF));
        frame(g, cx - 22, cy - 22, 44, 44, color);
    }

    private static void hitboxArt(GuiGraphicsExtractor g, int cx, int cy, double time) {
        int color = name.vantaclient.client.util.Palette.rgb(DropperUtilsConfig.get().hitboxColor);
        int x = cx + (int) Math.round(Math.sin(time * 1.6) * 16);
        MenuTheme.fill(g, x - 5, cy - 18, 10, 10, 3, 0xFF9AA0AC);
        MenuTheme.fill(g, x - 6, cy - 7, 12, 25, 3, 0xFF6C7280);
        frame(g, x - 11, cy - 21, 22, 42, color);
    }

    private static void damageTintArt(GuiGraphicsExtractor g, int cx, int cy, double time) {
        int color = name.vantaclient.client.util.Palette.rgb(DropperUtilsConfig.get().damageTintColor) & 0xFFFFFF;
        float fade = (float) Math.max(0.0, 1.0 - (time % 1.6));
        for (int i = 0; i < 6; i++) {
            int alpha = Math.round((200 - i * 32) * fade);
            frame(g, cx - 40 + i * 3, cy - 24 + i * 3, 80 - i * 6, 48 - i * 6, (alpha << 24) | color);
        }
    }

    private static void tntTimerArt(GuiGraphicsExtractor g, int cx, int cy, double time) {
        boolean flash = (int) (time * 4) % 2 == 0;
        MenuTheme.fill(g, cx - 16, cy - 8, 32, 30, 2, flash ? 0xFFEDE6E6 : 0xFFC4382F);
        MenuTheme.fill(g, cx - 16, cy + 2, 32, 10, 0, 0xFFF4F0E6);
        String left = String.format(java.util.Locale.ROOT, "%.1f", 4.0 - time % 4.0);
        var font = net.minecraft.client.Minecraft.getInstance().font;
        MenuTheme.text(g, font, left, cx - MenuTheme.width(font, left, MenuTheme.FONT_UI) / 2, cy - 16,
                0xFFFFFFFF, MenuTheme.FONT_UI);
    }

    private static void nowPlayingArt(GuiGraphicsExtractor g, int cx, int cy, double time) {
        MenuTheme.fill(g, cx - 42, cy - 16, 84, 32, 7, 0xFF1A1A22);
        MenuTheme.fill(g, cx - 38, cy - 12, 24, 24, 5, 0xFF6B4DFF);
        MenuTheme.fill(g, cx - 30, cy - 4, 8, 8, 4, 0xFFFFFFFF);
        for (int i = 0; i < 9; i++) {
            int height = 4 + (int) Math.round(Math.abs(Math.sin(time * 5.0 + i * 0.9)) * 14);
            MenuTheme.fill(g, cx - 8 + i * 5, cy + 9 - height, 3, height, 1, 0xFF7CF0A0);
        }
    }

    private static void durabilityWarningArt(GuiGraphicsExtractor g, int cx, int cy, double time) {
        texture(g, "item/diamond_pickaxe", cx - 14, cy - 20, 28);
        float left = (float) (1.0 - (time % 3.0) / 3.0) * 0.4f;
        MenuTheme.fill(g, cx - 20, cy + 14, 40, 5, 2, 0x60FFFFFF);
        MenuTheme.fill(g, cx - 20, cy + 14, Math.max(3, Math.round(40 * left)), 5, 2,
                left < 0.15f ? 0xFFFF5252 : 0xFFFFC04D);
    }

    private static void wavyCapeArt(GuiGraphicsExtractor g, int cx, int cy, double time) {
        for (int i = 0; i < 16; i++) {
            int wave = (int) Math.round(Math.sin(time * 4.0 - i * 0.42) * i * 0.45);
            MenuTheme.fill(g, cx - 13 + wave, cy - 23 + i * 3, 26, 3, 0, i % 4 < 2 ? 0xFF8B5CF6 : 0xFF7C3AED);
        }
    }

    /** A camera circling a player above a timeline whose playhead keeps pace with it. */
    private static void replayArt(GuiGraphicsExtractor g, int cx, int cy, double time, int hue) {
        double turn = time * 0.25 % 1.0;
        MenuTheme.fill(g, cx - 3, cy - 16, 6, 6, 3, 0xFFF6F4EE);
        MenuTheme.fill(g, cx - 4, cy - 9, 8, 11, 2, 0xFFF6F4EE);
        for (int i = 0; i < 28; i++) {
            double a = i * Math.PI * 2 / 28;
            MenuTheme.dot(g, cx + (int) Math.round(Math.cos(a) * 30), cy - 6 + (int) Math.round(Math.sin(a) * 12),
                    2, 0x55FFFFFF);
        }
        double a = turn * Math.PI * 2;
        int x = cx + (int) Math.round(Math.cos(a) * 30);
        int y = cy - 6 + (int) Math.round(Math.sin(a) * 12);
        MenuTheme.fill(g, x - 5, y - 4, 10, 8, 2, hue);
        MenuTheme.fill(g, x - 2, y - 2, 4, 4, 2, 0xFF101018);
        MenuTheme.fill(g, cx - 32, cy + 15, 64, 3, 1, 0x40FFFFFF);
        MenuTheme.fill(g, cx - 32, cy + 15, (int) (64 * turn), 3, 1, hue);
        MenuTheme.fill(g, cx - 12, cy + 12, 3, 9, 1, 0xFF4ADE80);
        MenuTheme.fill(g, cx + 14, cy + 12, 3, 9, 1, 0xFFFF4D5E);
        MenuTheme.fill(g, cx - 35 + (int) (64 * turn), cy + 13, 7, 7, 3, 0xFFF6F4EE);
    }

    private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        MenuTheme.fill(g, x, y, w, 2, 0, color);
        MenuTheme.fill(g, x, y + h - 2, w, 2, 0, color);
        MenuTheme.fill(g, x, y + 2, 2, h - 4, 0, color);
        MenuTheme.fill(g, x + w - 2, y + 2, 2, h - 4, 0, color);
    }

    private static void popCounter(GuiGraphicsExtractor g, int cx, int cy, double time) {
        texture(g, "item/totem_of_undying", cx - 46, cy - 12, 24);
        int pops = 1 + (int) (time / 1.2) % 4;
        VantaText.draw(g, "Steve  -" + pops, cx - 16, cy - 6, 9, 0xFFF6F4EE, Weight.MEDIUM);
        VantaText.draw(g, "Alex  -1", cx - 16, cy + 8, 9, 0xFFAAAAAA, Weight.MEDIUM);
    }

    /** The camera circles the player, who keeps facing the same way. */
    private static void freelook(GuiGraphicsExtractor g, int cx, int cy, double time, int hue) {
        MenuTheme.fill(g, cx - 7, cy - 7, 14, 14, 3, 0xFF8B6B4A);
        MenuTheme.fill(g, cx - 2, cy - 17, 4, 10, 1, 0xFFF6F4EE);
        double angle = Math.PI / 2 + Math.sin(time * 1.2) * 2.4;
        for (int i = -8; i <= 8; i++) {
            double a = Math.PI / 2 + i * 0.3;
            MenuTheme.dot(g, cx + (int) Math.round(Math.cos(a) * 34), cy + (int) Math.round(Math.sin(a) * 22),
                    2, 0x55FFFFFF);
        }
        MenuTheme.dot(g, cx + (int) Math.round(Math.cos(angle) * 34),
                cy + (int) Math.round(Math.sin(angle) * 22), 9, hue);
    }

    private static void swing(GuiGraphicsExtractor g, int cx, int bottom, double time) {
        double phase = (time * 1.6) % 1.0;
        double angle = Math.toRadians(-125 + 95 * Math.sin(phase * Math.PI));
        for (int i = 0; i < 16; i++) {
            int px = cx + (int) Math.round(Math.cos(angle) * i * 2.6);
            int py = bottom + (int) Math.round(Math.sin(angle) * i * 2.6);
            MenuTheme.fill(g, px - 2, py - 2, i < 4 ? 4 : 6, i < 4 ? 4 : 6, 2, i < 4 ? 0xFF8B5A2B : 0xFF6FE3E1);
        }
    }
}
