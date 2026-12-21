package name.vantaclient.client.init;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.util.FpsAdvisor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** Samples the frame rate once a second while playing and, at most once a week, suggests the Performance preset. */
public final class FpsAdviceService {
    private static int ticks;
    private static int secondsInWorld;
    private static ClientLevel level;

    private FpsAdviceService() {}

    public static void tick(Minecraft client) {
        if (client.level == null || client.player == null) {
            level = null;
            secondsInWorld = 0;
            FpsAdvisor.reset();
            return;
        }
        if (client.level != level) {
            level = client.level;
            secondsInWorld = 0;
            ticks = 0;
            FpsAdvisor.reset();
        }
        // A menu or the pause screen is not gameplay, so it neither counts nor resets the window.
        if (client.gui.screen() != null || client.isPaused()) return;
        if (++ticks < 20) return;
        ticks = 0;
        if (++secondsInWorld <= FpsAdvisor.WARMUP_SECONDS) return;
        FpsAdvisor.record(client.getFps());

        int[] window = FpsAdvisor.window();
        if (window == null) return;
        VantaClientPreferences preferences = VantaClientPreferences.get();
        long now = System.currentTimeMillis();
        if (!FpsAdvisor.shouldNotify(FpsAdvisor.sustainedLow(window), client.options.renderDistance().get(),
                client.options.framerateLimit().get(), preferences.memoryAdviceMuted, now, preferences.fpsAdviceLastNotice)) {
            return;
        }
        preferences.fpsAdviceLastNotice = now;
        VantaClientPreferences.save();
        VantaNotificationManager.warning("Low frame rate",
                "Averaging " + FpsAdvisor.average(window) + " FPS. The Performance preset can raise it. "
                        + "Apply it under Preferences > Performance.");
    }
}
