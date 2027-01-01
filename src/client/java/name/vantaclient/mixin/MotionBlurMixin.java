package name.vantaclient.mixin;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import name.vantaclient.client.feature.MotionBlurFeature;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import name.vantaclient.client.render.LobbyGradeRenderer;
import name.vantaclient.client.render.MotionBlurRenderer;
import name.vantaclient.client.render.WorldView;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class MotionBlurMixin {
    @Shadow @Final private CrossFrameResourcePool resourcePool;
    @Shadow @Final private Camera mainCamera;

    /** Notes the camera the world is about to be drawn with. */
    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private Matrix4f dropperutils$captureView(Matrix4f projection) {
        WorldView.capture(projection, this.mainCamera);
        return projection;
    }

    /** The world is complete and its depth is still there; the 3D hand has not been drawn yet. */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"))
    private void dropperutils$renderMotionBlur(CallbackInfo ci) {
        if (MotionBlurFeature.INSTANCE.isEnabled()) {
            MotionBlurRenderer.render(this.resourcePool);
        } else {
            MotionBlurRenderer.reset();
        }
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void dropperutils$renderLobbyGrade(CallbackInfo ci) {
        if (VantaLobbyWorld.isWorldReadyForDisplay()) {
            LobbyGradeRenderer.render(this.resourcePool);
        } else {
            LobbyGradeRenderer.reset();
        }
    }
}
