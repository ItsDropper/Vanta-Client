package name.vantaclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The lobby draws its own name tag in the interface layer, so the lobby character carries none
 * in the world. Only the lobby character is affected; every other entity keeps its vanilla tag.
 */
@Mixin(EntityRenderer.class)
public abstract class LobbyNameTagMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void vanta$dropLobbyNameTag(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
        if (VantaLobbyWorld.isLobbyAvatar(entity)) {
            state.nameTag = null;
        } else if (entity instanceof net.minecraft.world.entity.player.Player player && state.nameTag != null
                && !state.nameTag.getString().startsWith("\uE000")
                && name.vantaclient.client.social.VantaPresence.shows(player.getUUID())) {
            state.nameTag = name.vantaclient.client.social.VantaPresence.withIcon(state.nameTag);
        }
    }

    @Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
    private void vanta$skipLobbyNameTag(EntityRenderState state, PoseStack poseStack,
                                        SubmitNodeCollector collector, CameraRenderState cameraState,
                                        CallbackInfo ci) {
        if (VantaLobbyWorld.isDrawingLobby()) ci.cancel();
    }
}
