package name.vantaclient.client.hud;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.DebugHudFeature;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.util.AnchorStats;
import name.vantaclient.client.util.AnchorTracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class DebugHudElement extends HudElement {
    private long lastSnapshotTick = Long.MIN_VALUE;
    private String trackedText = "Tracked: 0";
    private String averageScanText = "Avg Scan: 0.000 ms";
    private String lastScanText = "Last Scan: 0.000 ms";

    public DebugHudElement() {
        super(DropperUtilsConfig.get().debugHudX, DropperUtilsConfig.get().debugHudY);
        scale = DropperUtilsConfig.get().debugHudScale;
    }

    @Override public boolean isPlaced() { return DebugHudFeature.INSTANCE.isEnabled(); }

    @Override public void setPlaced(boolean placed) {
        DebugHudFeature.INSTANCE.setEnabled(placed);
        DebugHudFeature.INSTANCE.saveConfig();
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override
    public boolean shouldRender() {
        return isPlaced();
    }

    @Override
    protected void renderElement(GuiGraphicsExtractor graphics) {
        refreshSnapshot();
        Minecraft mc = Minecraft.getInstance();
        HudText.draw(graphics, trackedText, 0, 0, 0xFFFFFFFF);
        HudText.draw(graphics, averageScanText, 0, 11, 0xFF00FF00);
        HudText.draw(graphics, lastScanText, 0, 22, 0xFFFFFF00);
    }

    private void refreshSnapshot() {
        Minecraft mc = Minecraft.getInstance();
        long gameTime = mc.level == null ? 0L : mc.level.getGameTime();
        if (lastSnapshotTick == gameTime) return;
        lastSnapshotTick = gameTime;
        trackedText = "Tracked: " + AnchorTracker.getTrackedAnchors().size();
        averageScanText = String.format("Avg Scan: %.3f ms", AnchorStats.getAverageScanTimeMs());
        lastScanText = String.format("Last Scan: %.3f ms", AnchorStats.getLastScanTimeMs());
    }

    @Override
    public int getWidth() {
        refreshSnapshot();
        Minecraft mc = Minecraft.getInstance();
        return Math.max(HudText.width(trackedText),
                Math.max(HudText.width(averageScanText), HudText.width(lastScanText)));
    }

    @Override
    public int getHeight() {
        return 22 + Minecraft.getInstance().font.lineHeight;
    }

    @Override
    public void savePosition() {
        DropperUtilsConfig.get().debugHudX = xPercent;
        DropperUtilsConfig.get().debugHudY = yPercent;
        DropperUtilsConfig.save();
    }

    @Override
    public void setScale(float value) {
        super.setScale(value);
        DropperUtilsConfig.get().debugHudScale = scale;
        DropperUtilsConfig.save();
    }
}
