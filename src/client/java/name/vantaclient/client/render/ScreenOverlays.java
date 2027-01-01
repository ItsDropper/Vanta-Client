package name.vantaclient.client.render;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.DamageTintFeature;
import name.vantaclient.client.feature.DurabilityWarningFeature;
import name.vantaclient.client.util.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** The hurt tint around the screen edges and the low durability warning. */
public final class ScreenOverlays {
    private ScreenOverlays() {}

    public static void render(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.hud.isHidden()) return;
        if (DamageTintFeature.INSTANCE.isEnabled()) tint(g, client);
        if (DurabilityWarningFeature.INSTANCE.isEnabled()) durability(g, client);
    }

    private static void tint(GuiGraphicsExtractor g, Minecraft client) {
        if (client.player.hurtTime <= 0 || client.player.hurtDuration <= 0) return;
        DropperUtilsConfig config = DropperUtilsConfig.get();
        float fade = client.player.hurtTime / (float) client.player.hurtDuration;
        int alpha = Math.round(255 * fade * config.damageTintStrength / 100.0f);
        int edge = Palette.withAlpha(Palette.rgb(config.damageTintColor), alpha);
        int clear = Palette.withAlpha(edge, 0);
        int width = g.guiWidth();
        int height = g.guiHeight();
        int depth = height / 3;
        g.fillGradient(0, 0, width, depth, edge, clear);
        g.fillGradient(0, height - depth, width, height, clear, edge);
        // Sides are stepped, since GUI gradients only run vertically.
        int step = Math.max(1, depth / 24);
        for (int i = 0; i < 24; i++) {
            float share = 1.0f - i / 24.0f;
            int color = Palette.withAlpha(edge, Math.round(alpha * share * share * 0.7f));
            g.fill(i * step, 0, (i + 1) * step, height, color);
            g.fill(width - (i + 1) * step, 0, width - i * step, height, color);
        }
    }

    private static void durability(GuiGraphicsExtractor g, Minecraft client) {
        float limit = DropperUtilsConfig.get().durabilityWarningPercent / 100.0f;
        ItemStack worst = ItemStack.EMPTY;
        float lowest = limit;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = client.player.getItemBySlot(slot);
            if (stack.isEmpty() || !stack.isDamageableItem()) continue;
            float left = 1.0f - stack.getDamageValue() / (float) stack.getMaxDamage();
            if (left <= lowest) {
                lowest = left;
                worst = stack;
            }
        }
        if (worst.isEmpty()) return;
        String text = worst.getHoverName().getString() + "  " + (worst.getMaxDamage() - worst.getDamageValue()) + " left";
        int width = client.font.width(text) + 24;
        int x = (g.guiWidth() - width) / 2;
        int y = g.guiHeight() / 2 + 24;
        g.fill(x, y, x + width, y + 20, 0xB0101014);
        g.item(worst, x + 2, y + 2);
        g.text(client.font, text, x + 20, y + 6, 0xFFFF6B6B, true);
    }
}
