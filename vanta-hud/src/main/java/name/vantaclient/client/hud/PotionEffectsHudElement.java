package name.vantaclient.client.hud;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.PotionEffectsFeature;
import name.vantaclient.client.hudeditor.HudElement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

import java.util.ArrayList;
import java.util.List;

public class PotionEffectsHudElement extends HudElement {
    private List<EffectSnapshot> snapshot = List.of();
    private final java.util.Map<Identifier, Integer> longest = new java.util.HashMap<>();
    private long lastSnapshotTick = Long.MIN_VALUE;
    private Object snapshotWorld;
    private Object snapshotPlayer;

    public PotionEffectsHudElement() {
        super(DropperUtilsConfig.get().potionHudX, DropperUtilsConfig.get().potionHudY);
        scale = DropperUtilsConfig.get().potionHudScale;
    }

    @Override public net.minecraft.world.item.ItemStack getLibraryIcon() { return new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.POTION); }

    @Override public boolean isPlaced() { return PotionEffectsFeature.INSTANCE.isEnabled(); }

    @Override public void setPlaced(boolean placed) {
        PotionEffectsFeature.INSTANCE.setEnabled(placed);
        PotionEffectsFeature.INSTANCE.saveConfig();
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override
    public boolean shouldRender() {
        return isPlaced();
    }

    @Override
    protected void renderElement(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        refreshSnapshot(mc);
        renderSnapshot(graphics);
    }

    private void refreshSnapshot(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            snapshot = List.of();
            lastSnapshotTick = Long.MIN_VALUE;
            snapshotWorld = null;
            snapshotPlayer = null;
            return;
        }
        if (hasSnapshotContextChanged(snapshotWorld, mc.level, snapshotPlayer, mc.player)) {
            snapshotWorld = mc.level;
            snapshotPlayer = mc.player;
            lastSnapshotTick = Long.MIN_VALUE;
        }
        long gameTime = mc.level.getGameTime();
        if (!shouldRefreshSnapshot(lastSnapshotTick, gameTime)) return;

        List<EffectSnapshot> updated = new ArrayList<>();
        for (MobEffectInstance effect : mc.player.getActiveEffects()) {
            String duration = MobEffectUtil.formatDuration(
                    effect, 1.0F, mc.level.tickRateManager().tickrate()).getString();
            Identifier texture = getTexture(effect);
            updated.add(new EffectSnapshot(texture, getEffectName(effect), duration,
                    remaining(texture, effect)));
        }
        snapshot = List.copyOf(updated);
        // Forget effects that have ended, so a new one starts with a full bar.
        longest.keySet().retainAll(updated.stream().map(EffectSnapshot::texture).toList());
        lastSnapshotTick = gameTime;
    }

    public static boolean hasSnapshotContextChanged(Object previousWorld, Object currentWorld,
                                                    Object previousPlayer, Object currentPlayer) {
        return previousWorld != currentWorld || previousPlayer != currentPlayer;
    }

    public static boolean shouldRefreshSnapshot(long lastSnapshotTick, long currentGameTime) {
        return lastSnapshotTick == Long.MIN_VALUE || currentGameTime < lastSnapshotTick
                || currentGameTime - lastSnapshotTick >= 5L;
    }

    private void renderSnapshot(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        int offset = 0;
        for (EffectSnapshot effect : snapshot) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, effect.texture(), 0, offset, 18, 18);
            HudText.draw(graphics, effect.name(), 22, offset + 1, HudText.INK);
            HudText.draw(graphics, effect.duration(), 22, offset + 10, 0xFFAAAAAA);
            if (effect.remaining() >= 0) {
                HudPaint.fill(graphics, 0, offset + 20, 18, 2, 1.0f, 0x8018191C);
                HudPaint.fill(graphics, 0, offset + 20, Math.round(18 * effect.remaining()), 2, 1.0f,
                        effect.remaining() > 0.2f ? 0xFF8CB8FF : 0xFFFF6B68);
            }
            offset += 24;
        }
    }

    /** The share of the effect left, measured from the longest duration seen; negative if it never ends. */
    private float remaining(Identifier key, MobEffectInstance effect) {
        if (effect.isInfiniteDuration()) return -1.0f;
        int ticks = effect.getDuration();
        int most = longest.merge(key, ticks, Math::max);
        return most <= 0 ? 0.0f : ticks / (float) most;
    }

    private static Identifier getTexture(MobEffectInstance effect) {
        return effect.getEffect().unwrapKey()
                .map(key -> key.identifier().withPrefix("mob_effect/"))
                .orElse(MissingTextureAtlasSprite.getLocation());
    }

    private static String getEffectName(MobEffectInstance effect) {
        String name = effect.getEffect().value().getDisplayName().getString();
        int amplifier = effect.getAmplifier();
        if (amplifier > 0) name += " " + toRoman(amplifier + 1);
        return name;
    }

    @Override public void savePosition() {
        DropperUtilsConfig.get().potionHudX = xPercent;
        DropperUtilsConfig.get().potionHudY = yPercent;
        DropperUtilsConfig.save();
    }

    @Override
    public int getWidth() {
        Minecraft mc = Minecraft.getInstance();
        refreshSnapshot(mc);
        int widestLabel = 0;
        for (EffectSnapshot effect : snapshot) {
            widestLabel = Math.max(widestLabel,
                    Math.max(HudText.width(effect.name()), HudText.width(effect.duration())));
        }
        return 22 + widestLabel;
    }

    @Override
    public int getHeight() {
        Minecraft mc = Minecraft.getInstance();
        refreshSnapshot(mc);
        int count = snapshot.size();
        if (count <= 0) return 24;
        return (count - 1) * 24 + Math.max(18, 10 + mc.font.lineHeight);
    }

    private static String toRoman(int number) {
        return switch (number) {
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> String.valueOf(number);
        };
    }

    private record EffectSnapshot(Identifier texture, String name, String duration, float remaining) {}

    @Override
    public void setScale(float value) {
        super.setScale(value);
        DropperUtilsConfig.get().potionHudScale = scale;
        DropperUtilsConfig.save();
    }
}
