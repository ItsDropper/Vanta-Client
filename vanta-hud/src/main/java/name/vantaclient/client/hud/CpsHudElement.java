package name.vantaclient.client.hud;

import name.vantaclient.client.feature.CpsHudFeature;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.feature.PerformanceOptimizerFeature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class CpsHudElement extends HudElement {
    public CpsHudElement() {
        super(name.vantaclient.client.config.DropperUtilsConfig.get().cpsHudX,
                name.vantaclient.client.config.DropperUtilsConfig.get().cpsHudY);
        scale = name.vantaclient.client.config.DropperUtilsConfig.get().cpsHudScale;
    }

    @Override public String getDisplayName() { return "CPS"; }

    @Override public boolean isPlaced() { return CpsHudFeature.INSTANCE.isEnabled(); }

    @Override public void setPlaced(boolean placed) {
        CpsHudFeature.INSTANCE.setEnabled(placed);
        CpsHudFeature.INSTANCE.saveConfig();
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override public boolean shouldRender() {
        return isPlaced();
    }

    @Override protected void renderElement(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        HudText.draw(graphics, getDisplayText(), 0, 0, 0xFFF6F4EE);
    }

    @Override public void savePosition() {
        var config = name.vantaclient.client.config.DropperUtilsConfig.get();
        config.cpsHudX = xPercent;
        config.cpsHudY = yPercent;
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override public void setScale(float value) {
        super.setScale(value);
        name.vantaclient.client.config.DropperUtilsConfig.get().cpsHudScale = scale;
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    private String getDisplayText() {
        return PerformanceOptimizerFeature.INSTANCE.isEnabled()
                ? HudPerformanceCache.getCpsText()
                : ClickRateTracker.getSnapshotText();
    }

    @Override
    public int getWidth() {
        return Math.max(1, HudText.width(getDisplayText()));
    }

    @Override public int getHeight() { return Minecraft.getInstance().font.lineHeight; }
}
