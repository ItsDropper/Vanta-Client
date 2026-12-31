package name.vantaclient.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.WavyCapeFeature;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;

/**
 * The vanilla cape cut into sixteen strips that ripple. Position and swing follow Minecraft's own cape;
 * only the bend along its length is added.
 */
public final class WavyCape {
    private static final int STRIPS = 16;
    private static final float DEG = (float) (Math.PI / 180.0);
    private static final float PIXEL = 1.0f / 16.0f;
    private static final float U = 1.0f / 64.0f;
    private static final float V = 1.0f / 32.0f;

    private WavyCape() {}

    /** Returns false to leave the cape to Minecraft (module off, no cape, or an elytra worn). */
    public static boolean submit(PlayerModel parent, PoseStack pose, SubmitNodeCollector collector, int light,
            AvatarRenderState state) {
        if (!WavyCapeFeature.INSTANCE.isEnabled() || state.isInvisible || !state.showCape
                || state.skin == null || state.skin.cape() == null || state.chestEquipment.is(Items.ELYTRA)) {
            return false;
        }
        DropperUtilsConfig config = DropperUtilsConfig.get();
        pose.pushPose();
        if (!state.chestEquipment.isEmpty()) pose.translate(0.0f, -0.053125f, 0.06875f);
        parent.setupAnim(state);
        parent.body.translateAndRotate(pose);
        pose.translate(0.0f, 0.0f, 2.0f * PIXEL);
        pose.mulPose(Axis.YP.rotation((float) Math.PI));
        pose.mulPose(new Quaternionf()
                .rotateY((float) -Math.PI)
                .rotateX((6.0f + state.capeLean / 2.0f + state.capeFlap) * DEG)
                .rotateZ(state.capeLean2 / 2.0f * DEG)
                .rotateY((180.0f - state.capeLean2 / 2.0f) * DEG));

        float time = (System.nanoTime() / 1_000_000L % 1_000_000L) / 1000.0f
                * 4.0f * config.wavyCapeSpeed / 100.0f;
        // Moving players get a stronger ripple than standing ones.
        float motion = 0.35f + Math.min(1.0f, Math.abs(state.capeLean) / 60.0f);
        float amplitude = 2.2f * config.wavyCapeStrength / 100.0f * motion;
        float[] bend = new float[STRIPS + 1];
        for (int i = 1; i <= STRIPS; i++) {
            float along = i / (float) STRIPS;
            // Only ever away from the back, so the cloth cannot pass through the player.
            bend[i] = -amplitude * along * (0.5f + 0.5f * (float) Math.sin(time - i * 0.42f));
        }
        collector.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(state.skin.cape().texturePath()),
                (entry, out) -> strips(entry, out, light, bend));
        pose.popPose();
        return true;
    }

    private static void strips(PoseStack.Pose pose, VertexConsumer out, int light, float[] bend) {
        float left = -5.0f;
        float right = 5.0f;
        for (int i = 0; i < STRIPS; i++) {
            float y0 = i;
            float y1 = i + 1;
            float o0 = bend[i] - 1.0f;
            float o1 = bend[i + 1] - 1.0f;
            float i0 = bend[i];
            float i1 = bend[i + 1];
            float v0 = (1 + i) * V;
            float v1 = (2 + i) * V;
            // Outside of the cape.
            quad(pose, out, light, left, y0, o0, U, v0, right, y0, o0, 11 * U, v0,
                    right, y1, o1, 11 * U, v1, left, y1, o1, U, v1, 0, -1);
            // Inside, facing the player's back.
            quad(pose, out, light, right, y0, i0, 12 * U, v0, left, y0, i0, 22 * U, v0,
                    left, y1, i1, 22 * U, v1, right, y1, i1, 12 * U, v1, 0, 1);
            // The two thin edges.
            quad(pose, out, light, left, y0, i0, 0, v0, left, y0, o0, U, v0,
                    left, y1, o1, U, v1, left, y1, i1, 0, v1, -1, 0);
            quad(pose, out, light, right, y0, o0, 11 * U, v0, right, y0, i0, 12 * U, v0,
                    right, y1, i1, 12 * U, v1, right, y1, o1, 11 * U, v1, 1, 0);
        }
        // Top and bottom caps.
        quad(pose, out, light, left, 0, 0, U, 0, right, 0, 0, 11 * U, 0,
                right, 0, -1, 11 * U, V, left, 0, -1, U, V, 0, -1);
        float end = bend[STRIPS];
        quad(pose, out, light, left, 16, end - 1, 11 * U, 0, right, 16, end - 1, 21 * U, 0,
                right, 16, end, 21 * U, V, left, 16, end, 11 * U, V, 0, 1);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer out, int light,
            float x0, float y0, float z0, float u0, float v0, float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2, float x3, float y3, float z3, float u3, float v3,
            float nx, float nz) {
        vertex(pose, out, light, x0, y0, z0, u0, v0, nx, nz);
        vertex(pose, out, light, x1, y1, z1, u1, v1, nx, nz);
        vertex(pose, out, light, x2, y2, z2, u2, v2, nx, nz);
        vertex(pose, out, light, x3, y3, z3, u3, v3, nx, nz);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, int light,
            float x, float y, float z, float u, float v, float nx, float nz) {
        out.addVertex(pose, x * PIXEL, y * PIXEL, z * PIXEL)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, 0.0f, nz);
    }
}
