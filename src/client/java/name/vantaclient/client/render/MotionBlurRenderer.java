package name.vantaclient.client.render;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import name.vantaclient.client.config.DropperUtilsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * Camera motion blur that behaves like a film shutter.
 *
 * <p>Each pixel is traced back to where the same point of the world was on screen one shutter time ago,
 * using the scene depth, and averaged along that path. The shutter time is fixed in milliseconds, so
 * the blur is as long at 60 FPS as at 600. Nothing is blended from earlier frames, so there are no
 * ghost images, and a still camera leaves the picture untouched. It runs after the world is drawn and
 * before the hand and HUD, which therefore stay sharp.
 */
public final class MotionBlurRenderer {
    private static final Identifier EFFECT_ID =
            Identifier.fromNamespaceAndPath("dropperutils", "motion_blur");
    /** The shutter time at 100%: one frame at 60 Hz. */
    private static final double FULL_SHUTTER_NANOS = 1_000_000_000.0 / 60.0;
    private static final float MAX_BLUR = 0.045f; // of the screen height
    private static final long STALE_NANOS = 100_000_000L;

    private record Pose(long time, Quaternionf orientation, Vec3 position) {}

    private static final PostUniforms UNIFORMS = new PostUniforms("MotionBlurUniforms", 160);
    private static final ArrayDeque<Pose> HISTORY = new ArrayDeque<>();
    private static Object previousLevel;
    private static boolean previousFirstPerson;
    private static boolean failed;

    private MotionBlurRenderer() {}

    public static void reset() {
        HISTORY.clear();
        previousLevel = null;
        failed = false;
    }

    public static void render(GraphicsResourceAllocator allocator) {
        if (failed) return;
        Minecraft client = Minecraft.getInstance();
        int amount = Math.max(0, Math.min(100, DropperUtilsConfig.get().motionBlurAmount));
        if (amount == 0 || !WorldView.valid() || client.player == null || client.level == null
                || client.gui.screen() != null) {
            HISTORY.clear();
            return;
        }

        long now = System.nanoTime();
        boolean firstPerson = client.options.getCameraType().isFirstPerson();
        Pose current = new Pose(now, new Quaternionf(WorldView.ORIENTATION), WorldView.position());
        Pose last = HISTORY.peekLast();
        // A new world, a change of view or a teleport is a cut, and a cut must not smear.
        if (client.level != previousLevel || firstPerson != previousFirstPerson
                || (last != null && (now - last.time() > STALE_NANOS
                || last.position().distanceToSqr(current.position()) > 64.0
                || Math.abs(last.orientation().dot(current.orientation())) < 0.7f))) {
            HISTORY.clear();
        }
        previousLevel = client.level;
        previousFirstPerson = firstPerson;

        long then = now - (long) (FULL_SHUTTER_NANOS * amount / 100.0);
        // Keep one pose from before the shutter opened, so there is something to interpolate from.
        while (HISTORY.size() > 1) {
            Iterator<Pose> oldest = HISTORY.iterator();
            oldest.next();
            if (oldest.next().time() > then) break;
            HISTORY.removeFirst();
        }
        Pose opened = poseAt(then, current);
        HISTORY.addLast(current);
        if (opened == null || (opened.position().distanceToSqr(current.position()) < 1.0e-8
                && Math.abs(opened.orientation().dot(current.orientation())) > 0.9999999f)) {
            return;
        }

        try {
            PostChain chain = client.getShaderManager().getPostChain(EFFECT_ID, LevelTargetBundle.MAIN_TARGETS);
            if (chain == null) return;
            Matrix4f inverse = WorldView.viewProjection(new Matrix4f()).invert();
            Vec3 moved = current.position().subtract(opened.position());
            Matrix4f previous = new Matrix4f(WorldView.PROJECTION)
                    .rotate(opened.orientation().conjugate(new Quaternionf()))
                    .translate((float) moved.x, (float) moved.y, (float) moved.z);

            // In third person the player moves with the camera, so the pixels around them stay sharp.
            float maskX = 0.0f;
            float maskY = 0.0f;
            float maskZ = 0.0f;
            float maskRadius = 0.0f;
            Entity entity = client.getCameraEntity();
            if (!firstPerson && entity != null) {
                float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                Vec3 middle = entity.getPosition(partial)
                        .add(0.0, entity.getBbHeight() * 0.5, 0.0).subtract(current.position());
                maskX = (float) middle.x;
                maskY = (float) middle.y;
                maskZ = (float) middle.z;
                maskRadius = entity.getBbHeight() * 0.65f;
            }

            float zeroToOne = PostUniforms.depthIsZeroToOne() ? 1.0f : 0.0f;
            float x = maskX;
            float y = maskY;
            float z = maskZ;
            float radius = maskRadius;
            UNIFORMS.write(chain, data -> data.putMat4f(inverse).putMat4f(previous)
                    .putVec4(MAX_BLUR, zeroToOne, 0.0f, 0.0f)
                    .putVec4(x, y, z, radius));
            chain.process(client.gameRenderer.mainRenderTarget(), allocator);
        } catch (Throwable error) {
            failed = true;
            System.err.println("[Vanta Client] Motion blur failed; turn it off and on to retry.");
            error.printStackTrace();
        }
    }

    /** Where the camera was at {@code time}, or null when there is no history yet. */
    private static Pose poseAt(long time, Pose current) {
        Pose before = null;
        Pose after = current;
        for (Pose pose : HISTORY) {
            if (pose.time() <= time) {
                before = pose;
            } else {
                after = pose;
                break;
            }
        }
        if (before == null) return HISTORY.peekFirst();
        float share = (float) (time - before.time()) / Math.max(1L, after.time() - before.time());
        return new Pose(time, before.orientation().slerp(after.orientation(), share, new Quaternionf()),
                before.position().lerp(after.position(), share));
    }
}
