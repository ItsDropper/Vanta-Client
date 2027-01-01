package name.vantaclient.client.render;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;

/** The camera the world is being drawn with this frame, for effects that need to work out view rays. */
public final class WorldView {
    public static final Matrix4f PROJECTION = new Matrix4f();
    /** The camera's orientation in the world. The view rotation is its conjugate. */
    public static final Quaternionf ORIENTATION = new Quaternionf();
    private static Vec3 position = Vec3.ZERO;
    private static boolean valid;

    private WorldView() {}

    public static void capture(Matrix4fc projection, Camera camera) {
        PROJECTION.set(projection);
        ORIENTATION.set(camera.rotation());
        position = camera.position();
        valid = true;
    }

    public static boolean valid() {
        return valid;
    }

    public static Vec3 position() {
        return position;
    }

    /** World directions around the camera to clip space. */
    public static Matrix4f viewProjection(Matrix4f out) {
        return out.set(PROJECTION).rotate(ORIENTATION.conjugate(new Quaternionf()));
    }
}
