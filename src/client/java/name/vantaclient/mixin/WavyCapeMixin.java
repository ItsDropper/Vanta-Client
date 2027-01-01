package name.vantaclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import name.vantaclient.client.render.WavyCape;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CapeLayer.class)
public abstract class WavyCapeMixin {
    @SuppressWarnings("unchecked")
    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void vanta$wave(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state,
            float yRot, float xRot, CallbackInfo ci) {
        PlayerModel parent = ((RenderLayer<AvatarRenderState, PlayerModel>) (Object) this).getParentModel();
        if (WavyCape.submit(parent, pose, collector, light, state)) ci.cancel();
    }
}
