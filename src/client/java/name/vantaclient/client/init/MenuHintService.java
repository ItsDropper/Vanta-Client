package name.vantaclient.client.init;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaNotificationManager;
import net.minecraft.client.Minecraft;

/** Once, a few seconds after the first world is joined, says which keys open the menu and zoom. */
public final class MenuHintService {
    private static final int DELAY_TICKS = 160;
    private static int ticks;

    private MenuHintService() {}

    public static void tick(Minecraft client) {
        VantaClientPreferences preferences = VantaClientPreferences.get();
        if (preferences.menuHintShown) return;
        if (client.level == null || client.player == null || client.gui.screen() != null) {
            ticks = 0;
            return;
        }
        if (++ticks < DELAY_TICKS) return;
        preferences.menuHintShown = true;
        VantaClientPreferences.save();
        VantaNotificationManager.info("Welcome to Vanta Client", message());
    }

    static String message() {
        StringBuilder text = new StringBuilder();
        if (Keybinds.guiKey != null) {
            text.append("Press ").append(Keybinds.guiKey.getTranslatedKeyMessage().getString())
                    .append(" to open the menu");
        } else {
            text.append("Open the menu from the title screen");
        }
        if (Keybinds.zoomKey != null && !Keybinds.zoomKey.isUnbound()) {
            text.append(". Hold ").append(Keybinds.zoomKey.getTranslatedKeyMessage().getString()).append(" to zoom");
        }
        return text.append(". Ctrl+F searches chat.").toString();
    }
}
