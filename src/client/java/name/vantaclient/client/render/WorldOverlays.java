package name.vantaclient.client.render;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.BlockHighlightFeature;
import name.vantaclient.client.feature.HitboxFeature;
import name.vantaclient.client.feature.TntTimerFeature;
import name.vantaclient.client.util.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Hitboxes, the targeted block's fill and TNT countdowns. */
public final class WorldOverlays {
    private WorldOverlays() {}

    private static int debugCalls;

    public static void emit(Frustum frustum, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || client.player == null) return;
        DropperUtilsConfig config = DropperUtilsConfig.get();
        if (debugCalls++ % 40 == 0) {
            int tnt = 0, living = 0, seen = 0;
            for (Entity e : level.entitiesForRendering()) {
                if (e instanceof PrimedTnt) tnt++;
                if (e instanceof LivingEntity) { living++; if (frustum.isVisible(e.getBoundingBox())) seen++; }
            }
            System.out.println("[overlay-debug] boxes=" + HitboxFeature.INSTANCE.isEnabled()
                    + " tntTimer=" + TntTimerFeature.INSTANCE.isEnabled() + " block=" + BlockHighlightFeature.INSTANCE.isEnabled()
                    + " tnt=" + tnt + " living=" + living + " visible=" + seen + " hit=" + client.hitResult.getType());
        }
        if (BlockHighlightFeature.INSTANCE.isEnabled() && config.blockHighlightFill > 0
                && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            fill(level, hit.getBlockPos(), config);
        }
        boolean boxes = HitboxFeature.INSTANCE.isEnabled();
        boolean timers = TntTimerFeature.INSTANCE.isEnabled();
        if (!boxes && !timers) return;

        int color = Palette.rgb(config.hitboxColor);
        GizmoStyle style = GizmoStyle.stroke(color, config.hitboxWidth);
        double range = (double) config.hitboxRange * config.hitboxRange;
        for (Entity entity : level.entitiesForRendering()) {
            if (timers && entity instanceof PrimedTnt tnt && entity.distanceToSqr(client.player) < 4096) {
                timer(tnt, partialTick);
            }
            if (!boxes || entity.isInvisible() || !(entity instanceof LivingEntity)
                    || config.hitboxPlayersOnly && !(entity instanceof Player)
                    || entity == client.getCameraEntity() && client.options.getCameraType().isFirstPerson()
                    || entity.distanceToSqr(client.player) > range) {
                continue;
            }
            Vec3 offset = entity.getPosition(partialTick).subtract(entity.position());
            AABB box = entity.getBoundingBox().move(offset);
            if (!frustum.isVisible(box)) continue;
            Gizmos.cuboid(box, style);
            Gizmos.cuboid(box.move(1.5, 0, 0), GizmoStyle.stroke(0xFFFF00FF, 8.0f)).setAlwaysOnTop();
            Gizmos.cuboid(box.move(-1.5, 0, 0), GizmoStyle.fill(0xFFFF00FF));
            if (config.hitboxLookLine) {
                Vec3 eye = entity.getEyePosition(partialTick);
                Gizmos.line(eye, eye.add(entity.getViewVector(partialTick)), color, config.hitboxWidth);
            }
        }
    }

    private static void fill(ClientLevel level, BlockPos pos, DropperUtilsConfig config) {
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        if (shape.isEmpty()) return;
        int color = Palette.withAlpha(Palette.rgb(config.blockHighlightColor),
                Math.round(config.blockHighlightFill * 2.55f));
        // Slightly larger than the block so the faces do not flicker against it.
        Gizmos.cuboid(shape.bounds().move(pos).inflate(0.002), GizmoStyle.fill(color));
    }

    private static void timer(PrimedTnt tnt, float partialTick) {
        float seconds = Math.max(0.0f, (tnt.getFuse() - partialTick) / 20.0f);
        int color = seconds > 2.0f ? 0xFFFFFFFF : seconds > 1.0f ? 0xFFFFC04D : 0xFFFF5252;
        Gizmos.billboardText(String.format(java.util.Locale.ROOT, "%.1f", seconds),
                tnt.getPosition(partialTick).add(0.0, 1.4, 0.0), TextGizmo.Style.forColorAndCentered(color));
    }
}
