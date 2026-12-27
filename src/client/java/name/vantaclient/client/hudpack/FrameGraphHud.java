package name.vantaclient.client.hudpack;

import name.vantaclient.api.hud.VantaHudElement;
import name.vantaclient.client.hud.HudPaint;
import name.vantaclient.client.hud.HudText;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Arrays;
import java.util.Locale;

/** Recent frame times as bars, with the slow-frame figure that an FPS counter hides. */
final class FrameGraphHud implements VantaHudElement {
    private static final int SAMPLES = 120;
    private static final int BARS = 60;
    private static final int WIDTH = BARS * 2 + 8;
    private static final int HEIGHT = 44;
    private static final int GRAPH_HEIGHT = 24;

    private final float[] millis = new float[SAMPLES];
    private int count;
    private int next;
    private long lastFrame;
    private long lastSummary;
    private String summary = "1% LOW  --";

    @Override public String id() { return "frame_graph"; }

    @Override public String displayName() { return "Frame time graph"; }

    @Override public int getWidth() { return WIDTH; }

    @Override public int getHeight() { return HEIGHT; }

    @Override public void render(GuiGraphicsExtractor graphics) {
        sample();
        HudPaint.fill(graphics, 0, 0, WIDTH, HEIGHT, 4.0f, 0x99121316);
        HudText.draw(graphics, summary, 4, 3, HudText.INK);
        for (int bar = 0; bar < BARS; bar++) {
            int age = BARS - 1 - bar;
            if (age >= count) continue;
            float time = millis[Math.floorMod(next - 1 - age, SAMPLES)];
            // The graph's full height is 50 ms, which is 20 FPS.
            int height = Math.max(1, Math.min(GRAPH_HEIGHT, Math.round(time / 50.0f * GRAPH_HEIGHT)));
            int color = time <= 17.0f ? 0xFF6EE97A : time <= 34.0f ? 0xFFFFD866 : 0xFFFF6B68;
            HudPaint.fill(graphics, 4 + bar * 2, HEIGHT - 4 - height, 1, height, 0.0f, color);
        }
    }

    private void sample() {
        long now = System.nanoTime();
        float time = (now - lastFrame) / 1.0e6f;
        lastFrame = now;
        // A gap this long means the HUD was hidden, not that one frame took that long.
        if (time > 1_000.0f) return;
        millis[next] = time;
        next = (next + 1) % SAMPLES;
        count = Math.min(SAMPLES, count + 1);
        if (now - lastSummary < 500_000_000L) return;
        lastSummary = now;
        float[] sorted = Arrays.copyOf(millis, count);
        Arrays.sort(sorted);
        float slow = sorted[Math.max(0, (int) Math.ceil(count * 0.99) - 1)];
        summary = String.format(Locale.ROOT, "1%% LOW  %.0f FPS", 1_000.0f / Math.max(0.1f, slow));
    }

    @Override public float initialX() { return 0.04f; }

    @Override public float initialY() { return 0.52f; }
}
