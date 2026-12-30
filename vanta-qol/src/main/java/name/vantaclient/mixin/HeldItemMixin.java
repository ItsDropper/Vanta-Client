package name.vantaclient.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import name.vantaclient.client.util.HeldItemTransform;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemInHandRenderer.class)
public abstract class HeldItemMixin {
    @WrapMethod(method = "renderArmWithItem")
    private void vanta$transformHand(AbstractClientPlayer player, float partialTick, float pitch,
            InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose,
            SubmitNodeCollector collector, int light, Operation<Void> original) {
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND
                ? player.getMainArm() : player.getMainArm().getOpposite();
        pose.pushPose();
        try {
            HeldItemTransform.apply(pose, stack, arm);
            original.call(player, partialTick, pitch, hand, swing, stack, equip, pose, collector, light);
        } finally {
            pose.popPose();
        }
    }
}
