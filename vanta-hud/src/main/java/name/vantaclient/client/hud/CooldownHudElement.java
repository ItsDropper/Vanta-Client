package name.vantaclient.client.hud;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.CooldownHudFeature;
import name.vantaclient.client.feature.HudEditorFeature;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.util.CooldownTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

public final class CooldownHudElement extends HudElement {
    public CooldownHudElement() {
        super(DropperUtilsConfig.get().cooldownHudX, DropperUtilsConfig.get().cooldownHudY);
        scale = DropperUtilsConfig.get().cooldownHudScale;
    }

    @Override public String getDisplayName() { return "Cooldowns"; }

    @Override public ItemStack getLibraryIcon() { return iconOf(Items.ENDER_PEARL); }

    @Override public boolean isPlaced() { return CooldownHudFeature.INSTANCE.isEnabled(); }

    @Override public void setPlaced(boolean placed) { CooldownHudFeature.INSTANCE.setEnabled(placed); }

    @Override public boolean shouldRender() { return isPlaced(); }

    @Override public void savePosition() {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        config.cooldownHudX = xPercent;
        config.cooldownHudY = yPercent;
        DropperUtilsConfig.save();
    }

    @Override public void setScale(float value) {
        super.setScale(value);
        DropperUtilsConfig.get().cooldownHudScale = scale;
        DropperUtilsConfig.save();
    }

    /** Example rows stand in while the layout is being edited and there is nothing to show. */
    private static boolean sampling() {
        return HudEditorFeature.INSTANCE.isEnabled() || HudPaint.isPreview();
    }

    private static List<CooldownTracker.Cooldown> rows() {
        List<CooldownTracker.Cooldown> active = CooldownTracker.active();
        if (!active.isEmpty() || !sampling()) return active;
        return List.of(
                new CooldownTracker.Cooldown(Identifier.withDefaultNamespace("ender_pearl"), 14, 20),
                new CooldownTracker.Cooldown(Identifier.withDefaultNamespace("shield"), 62, 100));
    }

    private static String seconds(int ticks) {
        return String.format(Locale.ROOT, "%.1fs", ticks / 20.0f);
    }

    @Override protected void renderElement(GuiGraphicsExtractor graphics) {
        int y = 0;
        for (CooldownTracker.Cooldown cooldown : rows()) {
            // iconOf: item stacks cannot be made on the title screen, where the HUD editor previews this.
            ItemStack icon = iconOf(BuiltInRegistries.ITEM.getValue(cooldown.group()));
            graphics.item(icon.isEmpty() ? iconOf(Items.CLOCK) : icon, 0, y);
            HudText.draw(graphics, seconds(cooldown.remaining()), 20, y + 4, HudText.INK);
            int bar = Math.max(1, Math.round(16.0f * cooldown.remaining() / Math.max(1, cooldown.total())));
            graphics.fill(0, y + 16, bar, y + 17, 0xFFF6F4EE);
            y += 19;
        }
    }

    @Override public int getWidth() {
        return 20 + HudText.width("00.0s");
    }

    @Override public int getHeight() {
        return Math.max(1, rows().size()) * 19 - 2;
    }
}
