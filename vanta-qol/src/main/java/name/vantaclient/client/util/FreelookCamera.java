package name.vantaclient.client.util;

import name.vantaclient.client.feature.FreelookFeature;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** A third-person camera that turns on its own while the key is held. The player does not turn. */
public final class FreelookCamera {
    private static boolean active;
    private static float yaw;
    private static float pitch;
    private static CameraType previous;

    private FreelookCamera() {}

    public static boolean active() { return active; }

    public static float yaw() { return yaw; }

    public static float pitch() { return pitch; }

    public static void tick(Minecraft client, KeyMapping key, boolean inputAllowed) {
        boolean wanted = FreelookFeature.INSTANCE.isEnabled() && inputAllowed
                && client.player != null && key != null && key.isDown();
        if (wanted == active) return;
        if (wanted) {
            yaw = client.player.getYRot();
            pitch = client.player.getXRot();
            previous = client.options.getCameraType();
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else {
            client.options.setCameraType(previous);
        }
        active = wanted;
    }

    /** Takes the mouse movement the player would have turned by, with the game's own factor. */
    public static void turn(double x, double y) {
        yaw += (float) x * 0.15f;
        pitch = Math.max(-90.0f, Math.min(90.0f, pitch + (float) y * 0.15f));
    }
}
