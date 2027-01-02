package name.vantaclient.client.replay;

import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.init.Keybinds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The recording light, and during playback a thin progress line while the timeline is closed. */
public final class ReplayHud {
    private ReplayHud() {}

    public static void render(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance();
        ReplayPlayer player = ReplayPlayer.get();
        ReplayRecorder recorder = ReplayRecorder.get();
        if (client.gui.screen() != null || (!player.active() && !recorder.recording())) return;
        Vg.enter();
        try {
            if (player.active()) {
                String hint = player.flying()
                        ? "Enter: use this view     Left click: break     Right click: place     Middle: pick     "
                                + Keybinds.replayStudioKey.getTranslatedKeyMessage().getString() + ": editor"
                        : Keybinds.replayStudioKey.getTranslatedKeyMessage().getString() + " for the editor";
                int w = MenuTheme.width(client.font, hint, MenuTheme.FONT_SMALL) + 24;
                int x = (g.guiWidth() - w) / 2;
                int y = g.guiHeight() - 30;
                MenuTheme.fill(g, x, y, w, 18, 9, 0xB0000000);
                MenuTheme.text(g, client.font, hint, x + 12, y + 9, 0xFFFFFFFF, MenuTheme.FONT_SMALL);
                // A crosshair, since the spectator view has none of its own.
                MenuTheme.fill(g, g.guiWidth() / 2 - 2, g.guiHeight() / 2 - 2, 4, 4, 2, 0xFFFFFFFF);
            } else {
                String text = "REC " + time(recorder.recordedTicks());
                int w = MenuTheme.width(client.font, text, MenuTheme.FONT_SMALL) + 26;
                int x = (g.guiWidth() - w) / 2;
                MenuTheme.fill(g, x, 4, w, 16, 8, 0xA0000000);
                int pulse = 150 + (int) (105 * Math.abs(Math.sin(System.currentTimeMillis() / 500.0)));
                MenuTheme.fill(g, x + 7, 9, 6, 6, 3, pulse << 24 | 0xFF4D5E);
                MenuTheme.text(g, client.font, text, x + 18, 12, 0xFFFFFFFF, MenuTheme.FONT_SMALL);
            }
        } finally {
            Vg.exit();
        }
    }

    public static String time(int ticks) {
        int seconds = Math.max(0, ticks) / 20;
        return seconds >= 3600
                ? String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    public static int markerColor(String kind) {
        return switch (kind) {
            case "kill" -> 0xFF4ADE80;
            case "death" -> 0xFFFF4D5E;
            case "combat" -> 0xFFFB923C;
            case "totem" -> 0xFFFACC15;
            default -> 0xFF7DD3FC;
        };
    }
}
