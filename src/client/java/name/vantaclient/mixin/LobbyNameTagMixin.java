package name.vantaclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The lobby draws its own name tag in the interface layer, so the world-space one is skipped. */
@Mixin(EntityRenderer.class)
public abstract class LobbyNameTagMixin {
    @Inject(method = "submitNameTag", at = @At("HEAD"), cancellable = true)
    private void vanta$skipLobbyNameTag(EntityRenderState state, PoseStack poseStack,
                                        SubmitNodeCollector collector, CameraRenderState cameraState,
                                        CallbackInfo ci) {
        if (VantaLobbyWorld.isDrawingLobby()) ci.cancel();
    }
}
