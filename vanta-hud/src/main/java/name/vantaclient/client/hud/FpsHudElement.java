package name.vantaclient.client.hud;

import name.vantaclient.client.feature.FpsHudFeature;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.feature.PerformanceOptimizerFeature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class FpsHudElement extends HudElement {
    private int lastDisplayedFps = Integer.MIN_VALUE;
    private String cachedFpsText = "FPS  --";
    public FpsHudElement() {
        super(name.vantaclient.client.config.DropperUtilsConfig.get().fpsHudX,
                name.vantaclient.client.config.DropperUtilsConfig.get().fpsHudY);
        scale = name.vantaclient.client.config.DropperUtilsConfig.get().fpsHudScale;
    }

    @Override public String getDisplayName() { return "FPS"; }

    @Override public boolean isPlaced() { return FpsHudFeature.INSTANCE.isEnabled(); }

    @Override public void setPlaced(boolean placed) {
        FpsHudFeature.INSTANCE.setEnabled(placed);
        FpsHudFeature.INSTANCE.saveConfig();
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override public boolean shouldRender() {
        return isPlaced();
    }

    @Override protected void renderElement(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        String text = getDisplayText(mc);
        HudText.draw(graphics, text, 0, 0, HudText.byValue(text, 30, 120));
    }

    @Override public void savePosition() {
        var config = name.vantaclient.client.config.DropperUtilsConfig.get();
        config.fpsHudX = xPercent;
        config.fpsHudY = yPercent;
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override public void setScale(float value) {
        super.setScale(value);
        name.vantaclient.client.config.DropperUtilsConfig.get().fpsHudScale = scale;
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    private String getDisplayText(Minecraft mc) {
        if (PerformanceOptimizerFeature.INSTANCE.isEnabled()) {
            return HudPerformanceCache.getFpsText();
        }
        int fps = mc.getFps();
        if (fps != lastDisplayedFps) {
            lastDisplayedFps = fps;
            cachedFpsText = "FPS  " + fps;
        }
        return cachedFpsText;
    }

    @Override
    public int getWidth() {
        Minecraft mc = Minecraft.getInstance();
        return Math.max(1, HudText.width(getDisplayText(mc)));
    }

    @Override public int getHeight() { return Minecraft.getInstance().font.lineHeight; }
}
