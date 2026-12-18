package name.vantaclient.client.init;

import name.vantaclient.client.util.PlayTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.time.LocalDate;

/** Adds a second of play time every 20 ticks while a world or server is open and the game is not paused. */
public final class PlayTimeService {
    private static final int SAVE_EVERY_SECONDS = 60;
    private static int ticks;
    private static int unsaved;

    private PlayTimeService() {}

    public static void tick(Minecraft client) {
        if (client.level == null || client.player == null || client.isPaused()) return;
        if (++ticks < 20) return;
        ticks = 0;
        PlayTime playTime = PlayTime.get();
        LocalDate today = LocalDate.now();
        playTime.add(today, place(client), 1L);
        if (++unsaved >= SAVE_EVERY_SECONDS) {
            unsaved = 0;
            playTime.prune(today);
            playTime.save();
        }
    }

    /** Writes pending time, for leaving a world or closing the game. */
    public static void flush() {
        unsaved = 0;
        PlayTime.get().save();
    }

    private static String place(Minecraft client) {
        if (client.hasSingleplayerServer() && client.getSingleplayerServer() != null) {
            return PlayTime.worldKey(client.getSingleplayerServer().getWorldData().getLevelName());
        }
        ServerData server = client.getCurrentServer();
        if (server != null) return PlayTime.serverKey(server.name != null && !server.name.isBlank() ? server.name : server.ip);
        return PlayTime.serverKey("Other");
    }
}
