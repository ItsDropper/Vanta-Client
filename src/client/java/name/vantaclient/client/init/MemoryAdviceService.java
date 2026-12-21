package name.vantaclient.client.init;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.util.MemoryAdvisor;
import net.minecraft.client.Minecraft;

/** Feeds {@link MemoryAdvisor} once a second and tells the player at most once every two days. */
public final class MemoryAdviceService {
    private static int ticks;

    private MemoryAdviceService() {}

    public static void tick(Minecraft client) {
        if (++ticks < 20) return;
        ticks = 0;
        long now = System.currentTimeMillis();
        MemoryAdvisor.sample(now);

        // Only interrupt while actually playing, never over a menu or a loading screen.
        if (client.level == null || client.gui.screen() != null) return;
        VantaClientPreferences preferences = VantaClientPreferences.get();
        MemoryAdvisor.Advice advice = MemoryAdvisor.latestAdvice();
        if (!MemoryAdvisor.shouldNotify(advice, MemoryAdvisor.consecutiveBadWindows(),
                preferences.memoryAdviceMuted, now, preferences.memoryAdviceLastNotice)) {
            return;
        }
        preferences.memoryAdviceLastNotice = now;
        VantaClientPreferences.save();
        VantaNotificationManager.warning(MemoryAdvisor.title(advice),
                MemoryAdvisor.message(advice, MemoryAdvisor.latestReading())
                        + " Details are under Preferences > Performance.");
    }
}
