package name.vantaclient.mixin;

import name.vantaclient.client.gui.lobby.VantaLobbyScene;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.Panorama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Applies the lobby camera's subtle cursor parallax to the actual 3D cubemap
 * transform used by Minecraft's title panorama.
 */
@Mixin(Panorama.class)
public abstract class PanoramaRendererMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void vanta$hidePanoramaWhenWorldIsReady(CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (VantaLobbyWorld.showsLobby(client.gui.screen()) && VantaLobbyWorld.isActive()) ci.cancel();
    }
    // The panorama is drawn from a render state that carries only the spin angle, so
    // the cursor parallax can move the yaw but no longer tilts the pitch.
    @ModifyArg(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/state/gui/PanoramaRenderState;<init>(F)V"
            ),
            index = 0
    )
    private float vanta$parallaxYaw(float spin) {
        return VantaLobbyWorld.showsLobby(Minecraft.getInstance().gui.screen())
                ? spin - VantaLobbyScene.camera().sceneYaw()
                : spin;
    }
}
