package name.vantaclient.client.hud;

import name.vantaclient.client.feature.KeystrokesFeature;
import name.vantaclient.client.hudeditor.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class KeystrokesHudElement extends HudElement {
    private static final int KEY_SIZE = 18;
    private static final int GAP = 3;

    private final float[] pressed = new float[7];
    private long lastFrame;

    public KeystrokesHudElement() {
        super(name.vantaclient.client.config.DropperUtilsConfig.get().keystrokesHudX,
                name.vantaclient.client.config.DropperUtilsConfig.get().keystrokesHudY);
        scale = name.vantaclient.client.config.DropperUtilsConfig.get().keystrokesHudScale;
    }

    @Override public boolean isPlaced() { return KeystrokesFeature.INSTANCE.isEnabled(); }

    @Override public void setPlaced(boolean placed) {
        KeystrokesFeature.INSTANCE.setEnabled(placed);
        KeystrokesFeature.INSTANCE.saveConfig();
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override public boolean shouldRender() {
        return isPlaced();
    }

    @Override protected void renderElement(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        // Frame-rate independent fade, so a tap is visible but never lingers.
        float step = Math.min(1.0f, (now - lastFrame) / 1.0e9f * 22.0f);
        lastFrame = now;
        int accent = name.vantaclient.client.config.VantaClientPreferences.get().accent.color();
        int row = KEY_SIZE + GAP;
        drawKey(graphics, 0, mc.options.keyUp.isDown(), "W", row, 0, KEY_SIZE, accent, step);
        drawKey(graphics, 1, mc.options.keyLeft.isDown(), "A", 0, row, KEY_SIZE, accent, step);
        drawKey(graphics, 2, mc.options.keyDown.isDown(), "S", row, row, KEY_SIZE, accent, step);
        drawKey(graphics, 3, mc.options.keyRight.isDown(), "D", row * 2, row, KEY_SIZE, accent, step);
        int half = (getWidth() - GAP) / 2;
        int leftCps = ClickRateTracker.getLeftCps();
        int rightCps = ClickRateTracker.getRightCps();
        drawKey(graphics, 4, mc.options.keyAttack.isDown(), leftCps > 0 ? leftCps + " CPS" : "LMB",
                0, row * 2, half, accent, step);
        drawKey(graphics, 5, mc.options.keyUse.isDown(), rightCps > 0 ? rightCps + " CPS" : "RMB",
                half + GAP, row * 2, getWidth() - half - GAP, accent, step);
        drawKey(graphics, 6, mc.options.keyJump.isDown(), "JUMP", 0, row * 3, getWidth(), accent, step);
    }

    private void drawKey(GuiGraphicsExtractor graphics, int key, boolean down, String label,
                         int x, int y, int width, int accent, float step) {
        pressed[key] = down ? 1.0f : pressed[key] + (0.0f - pressed[key]) * step;
        HudPaint.fill(graphics, x, y, width, KEY_SIZE, 4.0f,
                HudPaint.mix(0xB3121316, 0xF0000000 | accent & 0xFFFFFF, pressed[key]));
        HudText.drawCentered(graphics, label, x + width / 2, y + 5, HudText.INK);
    }

    @Override public void savePosition() {
        var config = name.vantaclient.client.config.DropperUtilsConfig.get();
        config.keystrokesHudX = xPercent;
        config.keystrokesHudY = yPercent;
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override public void setScale(float value) {
        super.setScale(value);
        name.vantaclient.client.config.DropperUtilsConfig.get().keystrokesHudScale = scale;
        name.vantaclient.client.config.DropperUtilsConfig.save();
    }

    @Override public int getWidth() { return KEY_SIZE * 3 + GAP * 2; }
    @Override public int getHeight() { return KEY_SIZE * 4 + GAP * 3; }
}
