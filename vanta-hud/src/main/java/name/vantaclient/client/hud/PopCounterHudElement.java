package name.vantaclient.client.hud;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.PopCounterFeature;
import name.vantaclient.client.feature.HudEditorFeature;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.util.PopTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

public final class PopCounterHudElement extends HudElement {
    public PopCounterHudElement() {
        super(DropperUtilsConfig.get().popCounterX, DropperUtilsConfig.get().popCounterY);
        scale = DropperUtilsConfig.get().popCounterScale;
    }

    @Override public String getDisplayName() { return "Totem pops"; }

    @Override public ItemStack getLibraryIcon() { return iconOf(Items.TOTEM_OF_UNDYING); }

    @Override public boolean isPlaced() { return PopCounterFeature.INSTANCE.isEnabled(); }

    @Override public void setPlaced(boolean placed) { PopCounterFeature.INSTANCE.setEnabled(placed); }

    @Override public boolean shouldRender() { return isPlaced(); }

    @Override public void savePosition() {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        config.popCounterX = xPercent;
        config.popCounterY = yPercent;
        DropperUtilsConfig.save();
    }

    @Override public void setScale(float value) {
        super.setScale(value);
        DropperUtilsConfig.get().popCounterScale = scale;
        DropperUtilsConfig.save();
    }

    /** Example rows stand in while the layout is being edited and there is nothing to show. */
    private static boolean sampling() {
        return HudEditorFeature.INSTANCE.isEnabled() || HudPaint.isPreview();
    }

    private static List<PopTracker.Pops> rows() {
        List<PopTracker.Pops> pops = PopTracker.recent(5);
        if (!pops.isEmpty() || !sampling()) return pops;
        return List.of(new PopTracker.Pops("Steve", 2), new PopTracker.Pops("Alex", 1));
    }

    private static String line(PopTracker.Pops pops) {
        return pops.name() + "  -" + pops.count();
    }

    @Override protected void renderElement(GuiGraphicsExtractor graphics) {
        int step = Minecraft.getInstance().font.lineHeight + 2;
        int y = 0;
        for (PopTracker.Pops pops : rows()) {
            HudText.draw(graphics, line(pops), 0, y, HudText.INK);
            y += step;
        }
    }

    @Override public int getWidth() {
        int width = 1;
        for (PopTracker.Pops pops : rows()) width = Math.max(width, HudText.width(line(pops)));
        return width;
    }

    @Override public int getHeight() {
        return Math.max(1, rows().size()) * (Minecraft.getInstance().font.lineHeight + 2) - 2;
    }
}
