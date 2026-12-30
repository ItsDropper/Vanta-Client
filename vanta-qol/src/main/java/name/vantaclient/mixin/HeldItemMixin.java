package name.vantaclient.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import name.vantaclient.client.util.HeldItemTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class HeldItemMixin {
    @WrapMethod(method = "submitArmWithItem")
    private void vanta$transformHand(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
            float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip,
            PoseStack pose, SubmitNodeCollector collector, int light, Operation<Void> original) {
        var local = Minecraft.getInstance().player;
        HumanoidArm main = local == null ? HumanoidArm.RIGHT : local.getMainArm();
        pose.pushPose();
        try {
            HeldItemTransform.apply(pose, stack, hand == InteractionHand.MAIN_HAND ? main : main.getOpposite());
            original.call(player, hands, partialTick, pitch, hand, swing, stack, equip, pose, collector, light);
        } finally {
            pose.popPose();
        }
    }
}
