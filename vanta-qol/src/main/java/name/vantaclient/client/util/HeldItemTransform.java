package name.vantaclient.client.util;

import com.mojang.blaze3d.vertex.PoseStack;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.ItemSizeFeature;
import name.vantaclient.client.feature.LowShieldFeature;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

/** Moves and resizes one first-person hand. Only what is drawn changes. */
public final class HeldItemTransform {
    // Where the game places a held item in front of the camera.
    private static final float HAND_X = 0.56f;
    private static final float HAND_Y = -0.52f;
    private static final float HAND_Z = -0.72f;

    private HeldItemTransform() {}

    public static void apply(PoseStack pose, ItemStack stack, HumanoidArm arm) {
        if (stack.isEmpty()) return;
        DropperUtilsConfig config = DropperUtilsConfig.get();
        if (LowShieldFeature.INSTANCE.isEnabled() && stack.getItem() instanceof ShieldItem) {
            float outward = (arm == HumanoidArm.RIGHT ? 0.3f : -0.3f) * config.lowShieldSide / 100.0f;
            pose.translate(outward, -0.4f * config.lowShieldAmount / 100.0f, 0.0f);
        }
        if (ItemSizeFeature.INSTANCE.isEnabled()) {
            float x = arm == HumanoidArm.RIGHT ? HAND_X : -HAND_X;
            float scale = ItemSizes.percentFor(stack) / 100.0f;
            // Scaled around the hand: scaling around the camera would not change the apparent size.
            pose.translate(x, HAND_Y + config.itemHeight / 200.0f, HAND_Z);
            pose.scale(scale, scale, scale);
            pose.translate(-x, -HAND_Y, -HAND_Z);
        }
    }
}
