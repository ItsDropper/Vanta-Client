package name.vantaclient.client.replay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The camera that films a player. It always looks at them, turns without jerking, and moves in rather
 * than letting a wall come between.
 */
final class ReplayCamera {
    private Vec3 pivot;
    private Vec3 pivotBefore;
    private float yaw;
    private float yawBefore;
    private double arm;
    private double armBefore;
    private CameraPath.Key last;

    /** After a cut: the next tick starts exactly on the player instead of gliding over from elsewhere. */
    void cut() {
        pivot = null;
    }

    void forget() {
        pivot = null;
        last = null;
    }

    /** The last view there was, for when the filmed player is not in the world. */
    CameraPath.Key last() {
        return last;
    }

    private static Vec3 pivotOf(AbstractClientPlayer target) {
        return target.getEyePosition(1).add(0, -0.15, 0);
    }

    void tick(AbstractClientPlayer target, ReplayProject.Clip clip, double tick) {
        if (target == null) return;
        Vec3 now = pivotOf(target);
        float facing = target.getYHeadRot();
        if (pivot == null || now.distanceToSqr(pivot) > 64) {
            pivot = pivotBefore = now;
            yaw = yawBefore = facing;
            arm = armBefore = reach(pivot, direction(clip, yaw, tick), clip.rig().distance());
            return;
        }
        pivotBefore = pivot;
        yawBefore = yaw;
        armBefore = arm;
        // Jumps and steps are softened; sideways the player stays centred.
        pivot = new Vec3(now.x, Mth.lerp(0.45, pivot.y, now.y), now.z);
        yaw += Mth.wrapDegrees(facing - yaw) * 0.22f;
        double room = reach(pivot, direction(clip, yaw, tick), clip.rig().distance());
        arm = room < arm ? room : Mth.lerp(0.25, arm, room);
    }

    CameraPath.Key frame(AbstractClientPlayer target, ReplayProject.Clip clip, double tick, float partial, float fov) {
        if (target == null) return last;
        if (pivot == null) tick(target, clip, tick);
        Vec3 at = pivotBefore.lerp(pivot, partial);
        float facing = yawBefore + Mth.wrapDegrees(yaw - yawBefore) * partial;
        Vec3 look = direction(clip, facing, tick);
        double distance = Math.min(Mth.lerp(partial, armBefore, arm), reach(at, look, clip.rig().distance()));
        Vec3 from = at.subtract(look.scale(distance));
        last = new CameraPath.Key(from.x, from.y, from.z, heading(clip, facing, tick), clip.rig().pitch(), fov);
        return last;
    }

    private static float heading(ReplayProject.Clip clip, float facing, double tick) {
        // An orbit takes twelve seconds of video for one turn.
        float base = clip.cam() == ReplayProject.Cam.ORBIT ? (float) ((tick - clip.in()) / clip.speed() * 1.5)
                : facing;
        return Mth.wrapDegrees(base + clip.rig().yaw());
    }

    private static Vec3 direction(ReplayProject.Clip clip, float facing, double tick) {
        return Vec3.directionFromRotation(clip.rig().pitch(), heading(clip, facing, tick));
    }

    /** How far back the camera can go before something solid is in the way. */
    private static double reach(Vec3 pivot, Vec3 look, double wanted) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return wanted;
        double free = wanted;
        // Four corners around the lens, so its edges do not cut into a wall either.
        for (int i = 0; i < 4; i++) {
            Vec3 corner = new Vec3((i & 1) * 0.24 - 0.12, (i >> 1) * 0.24 - 0.12, (i & 1) * 0.24 - 0.12);
            Vec3 from = pivot.add(corner);
            HitResult hit = client.level.clip(new ClipContext(from, from.subtract(look.scale(wanted + 0.2)),
                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
            if (hit.getType() != HitResult.Type.MISS) {
                free = Math.min(free, hit.getLocation().distanceTo(from) - 0.2);
            }
        }
        return Math.max(0.5, free);
    }
}
