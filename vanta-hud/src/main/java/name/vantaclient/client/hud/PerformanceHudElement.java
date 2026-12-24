package name.vantaclient.client.hud;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.PerformanceOptimizerFeature;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.util.ClientPerformanceMetrics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class PerformanceHudElement extends HudElement {
    private long lastUpdateTick = Long.MIN_VALUE;
    private String fpsText = "FPS  --";
    private String worldText = "WORLD  -- ms";
    private String tickText = "TICK  -- ms";

    public PerformanceHudElement() {
        super(DropperUtilsConfig.get().performanceHudX, DropperUtilsConfig.get().performanceHudY);
        scale = DropperUtilsConfig.get().performanceHudScale;
    }

    @Override
    public boolean isPlaced() {
        return name.vantaclient.client.config.VantaClientPreferences.get().isHudPlaced(getBackgroundId());
    }

    @Override
    public void setPlaced(boolean placed) {
        name.vantaclient.client.config.VantaClientPreferences.get().setHudPlaced(getBackgroundId(), placed);
        if (placed) {
            PerformanceOptimizerFeature.INSTANCE.setEnabled(true);
            PerformanceOptimizerFeature.INSTANCE.saveConfig();
            name.vantaclient.client.config.DropperUtilsConfig.save();
        }
    }

    @Override
    public boolean shouldRender() {
        return isPlaced() && PerformanceOptimizerFeature.INSTANCE.isEnabled();
    }

    @Override
    protected void renderElement(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        refreshSnapshot(mc);
        HudText.draw(graphics, "VANTA PERFORMANCE", 0, 0, 0xFF8CB8FF);
        HudText.draw(graphics, fpsText, 0, 11, 0xFFF6F4EE);
        HudText.draw(graphics, worldText, 0, 21, 0xFFDFDDD7);
        HudText.draw(graphics, tickText, 0, 31, 0xFFDFDDD7);
    }

    private void refreshSnapshot(Minecraft mc) {
        long gameTime = mc.level == null ? 0L : mc.level.getGameTime();
        if (lastUpdateTick != Long.MIN_VALUE && gameTime >= lastUpdateTick
                && gameTime - lastUpdateTick < 5L) return;
        lastUpdateTick = gameTime;
        if (mc.level == null) {
            fpsText = "FPS  " + mc.getFps();
            worldText = "WORLD  -- ms";
            tickText = "TICK  -- ms";
            return;
        }
        fpsText = "FPS  " + mc.getFps();
        worldText = "WORLD  " + format(ClientPerformanceMetrics.getAverageWorldRenderMs()) + " ms";
        tickText = "TICK  " + format(ClientPerformanceMetrics.getAverageClientTickMs()) + " ms";
    }

    private static String format(double value) {
        if (!Double.isFinite(value) || value <= 0.0) return "--";
        return String.valueOf(Math.round(value * 100.0) / 100.0);
    }

    @Override public void savePosition() {
        DropperUtilsConfig.get().performanceHudX = xPercent;
        DropperUtilsConfig.get().performanceHudY = yPercent;
        DropperUtilsConfig.save();
    }

    @Override
    public void setScale(float value) {
        super.setScale(value);
        DropperUtilsConfig.get().performanceHudScale = scale;
        DropperUtilsConfig.save();
    }

    @Override
    public int getWidth() {
        Minecraft mc = Minecraft.getInstance();
        refreshSnapshot(mc);
        return Math.max(HudText.width("VANTA PERFORMANCE"),
                Math.max(HudText.width(fpsText),
                        Math.max(HudText.width(worldText), HudText.width(tickText))));
    }

    @Override
    public int getHeight() {
        return 31 + Minecraft.getInstance().font.lineHeight;
    }
}
