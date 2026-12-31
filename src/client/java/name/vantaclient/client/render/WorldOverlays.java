package name.vantaclient.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.BlockHighlightFeature;
import name.vantaclient.client.feature.HitboxFeature;
import name.vantaclient.client.util.Palette;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Hitboxes and the targeted block's fill, drawn into the world so walls still hide them. */
public final class WorldOverlays {
    private WorldOverlays() {}

    public static void render(MultiBufferSource.BufferSource buffers) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || client.player == null || client.options.hideGui) return;
        boolean fill = BlockHighlightFeature.INSTANCE.isEnabled()
                && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK;
        boolean boxes = HitboxFeature.INSTANCE.isEnabled();
        if (!fill && !boxes) return;

        DropperUtilsConfig config = DropperUtilsConfig.get();
        Camera camera = client.gameRenderer.getMainCamera();
        Vec3 eye = camera.position();
        PoseStack pose = new PoseStack();
        if (boxes) hitboxes(client, level, config, buffers, pose, eye);
        if (fill && config.blockHighlightFill > 0) {
            fill(level, ((BlockHitResult) client.hitResult).getBlockPos(), config, buffers, pose, eye);
        }
        buffers.endBatch();
    }

    private static void hitboxes(Minecraft client, ClientLevel level, DropperUtilsConfig config,
            MultiBufferSource.BufferSource buffers, PoseStack pose, Vec3 eye) {
        VertexConsumer lines = buffers.getBuffer(RenderTypes.lines());
        int color = Palette.rgb(config.hitboxColor);
        float width = config.hitboxWidth;
        double range = (double) config.hitboxRange * config.hitboxRange;
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 forward = client.gameRenderer.getMainCamera().entity().getViewVector(partialTick);
        boolean firstPerson = client.options.getCameraType().isFirstPerson();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity) || entity.isInvisible()
                    || config.hitboxPlayersOnly && !(entity instanceof Player)
                    || firstPerson && entity == client.getCameraEntity()
                    || entity.distanceToSqr(client.player) > range) {
                continue;
            }
            // Well behind the camera: nothing of it can be on screen.
            if (firstPerson && entity.position().subtract(eye).dot(forward) < -4.0) continue;
            Vec3 offset = entity.getPosition(partialTick).subtract(entity.position());
            AABB box = entity.getBoundingBox();
            pose.pushPose();
            // One unit cube, stretched per entity, so nothing is allocated for its edges.
            pose.translate(box.minX + offset.x - eye.x, box.minY + offset.y - eye.y, box.minZ + offset.z - eye.z);
            pose.scale((float) box.getXsize(), (float) box.getYsize(), (float) box.getZsize());
            ShapeRenderer.renderShape(pose, lines, Shapes.block(), 0.0, 0.0, 0.0, color, width);
            pose.popPose();
            if (config.hitboxLookLine) {
                Vec3 from = entity.getEyePosition(partialTick).subtract(eye);
                Vec3 look = entity.getViewVector(partialTick);
                Vec3 to = from.add(look);
                line(pose.last(), lines, from, look, color, width);
                line(pose.last(), lines, to, look, color, width);
            }
        }
    }

    private static void line(PoseStack.Pose pose, VertexConsumer out, Vec3 at, Vec3 direction, int color, float width) {
        out.addVertex(pose, (float) at.x, (float) at.y, (float) at.z)
                .setColor(color)
                .setNormal(pose, (float) direction.x, (float) direction.y, (float) direction.z)
                .setLineWidth(width);
    }

    private static void fill(ClientLevel level, BlockPos pos, DropperUtilsConfig config,
            MultiBufferSource.BufferSource buffers, PoseStack pose, Vec3 eye) {
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        if (shape.isEmpty()) return;
        int color = Palette.withAlpha(Palette.rgb(config.blockHighlightColor),
                Math.round(config.blockHighlightFill * 2.55f));
        // Slightly larger than the block so the faces do not flicker against it.
        AABB box = shape.bounds().inflate(0.002);
        VertexConsumer quads = buffers.getBuffer(RenderTypes.debugQuads());
        float x0 = (float) (pos.getX() + box.minX - eye.x);
        float y0 = (float) (pos.getY() + box.minY - eye.y);
        float z0 = (float) (pos.getZ() + box.minZ - eye.z);
        float x1 = (float) (pos.getX() + box.maxX - eye.x);
        float y1 = (float) (pos.getY() + box.maxY - eye.y);
        float z1 = (float) (pos.getZ() + box.maxZ - eye.z);
        PoseStack.Pose last = pose.last();
        quad(last, quads, color, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(last, quads, color, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(last, quads, color, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(last, quads, color, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(last, quads, color, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(last, quads, color, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer out, int color,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3) {
        out.addVertex(pose, x0, y0, z0).setColor(color);
        out.addVertex(pose, x1, y1, z1).setColor(color);
        out.addVertex(pose, x2, y2, z2).setColor(color);
        out.addVertex(pose, x3, y3, z3).setColor(color);
    }
}
