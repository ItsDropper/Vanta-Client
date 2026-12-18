package name.vantaclient.mixin;

import name.vantaclient.client.gui.lobby.VantaLobbyScene;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.PanoramaRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Applies the lobby camera's subtle cursor parallax to the actual 3D cubemap
 * transform used by Minecraft's title panorama.
 */
@Mixin(PanoramaRenderer.class)
public abstract class PanoramaRendererMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void vanta$hidePanoramaWhenWorldIsReady(CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (VantaLobbyWorld.showsLobby(client.screen) && VantaLobbyWorld.isActive()) ci.cancel();
    }
    @ModifyArg(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/CubeMap;render(Lnet/minecraft/client/Minecraft;FF)V"
            ),
            index = 1
    )
    private float vanta$parallaxPitch(float pitch) {
        return VantaLobbyWorld.showsLobby(Minecraft.getInstance().screen)
                ? pitch + VantaLobbyScene.camera().scenePitch()
                : pitch;
    }

    @ModifyArg(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/CubeMap;render(Lnet/minecraft/client/Minecraft;FF)V"
            ),
            index = 2
    )
    private float vanta$parallaxYaw(float yaw) {
        return VantaLobbyWorld.showsLobby(Minecraft.getInstance().screen)
                ? yaw + VantaLobbyScene.camera().sceneYaw()
                : yaw;
    }
}
