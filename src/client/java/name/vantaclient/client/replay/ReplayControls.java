package name.vantaclient.client.replay;

import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.ReplayFeature;
import name.vantaclient.client.gui.ReplayLibraryScreen;
import name.vantaclient.client.gui.ReplayStudioScreen;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.init.Keybinds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Runs the recorder and player once per tick and answers the replay keys. */
public final class ReplayControls {
    private static boolean useHeld;

    private ReplayControls() {}

    public static void tick(Minecraft client, boolean inputAllowed) {
        ReplayRecorder recorder = ReplayRecorder.get();
        ReplayPlayer player = ReplayPlayer.get();
        recorder.tick(client);
        player.tick(client);

        boolean record = pressed(Keybinds.replayRecordKey);
        boolean clip = pressed(Keybinds.replayClipKey);
        boolean marker = pressed(Keybinds.replayMarkerKey);
        boolean studio = pressed(Keybinds.replayStudioKey);
        if (!inputAllowed) return;
        if (player.active()) {
            // Flight ends where it is: the editor opens on the same view.
            boolean use = InputConstants.isKeyDown(client.getWindow(), GLFW.GLFW_KEY_ENTER);
            if (client.screen == null && player.flying() && (studio || use && !useHeld)) {
                player.setFree(player.view());
                player.setFlying(false);
                client.setScreen(ReplayStudioScreen.inWorld());
            }
            useHeld = use;
            return;
        }
        if (!ReplayFeature.INSTANCE.isEnabled()) return;
        if (studio) {
            client.setScreen(new ReplayLibraryScreen(null));
        } else if (record) {
            if (recorder.recording()) recorder.stopSession();
            else recorder.startSession();
        } else if (clip) {
            recorder.saveClip(DropperUtilsConfig.get().replayBufferSeconds);
        } else if (marker && recorder.buffering()) {
            recorder.mark("manual", "Marker");
            VantaNotificationManager.info("Vanta Replay", "Marker added");
        }
    }

    private static boolean pressed(KeyMapping key) {
        boolean pressed = false;
        while (key.consumeClick()) pressed = true;
        return pressed;
    }
}
