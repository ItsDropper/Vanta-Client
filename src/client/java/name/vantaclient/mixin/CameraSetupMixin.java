package name.vantaclient.mixin;

import name.vantaclient.client.feature.ZoomFeature;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Camera owns both the view transform and, since 26.1, the field of view.
 * update() is the final owner of the view transform for each world frame, so the title
 * lobby controller is re-applied after it. tickFov() smooths the FOV modifier toward a
 * target each tick; zoom scales that target and sets how quickly it follows.
 */
@Mixin(Camera.class)
public abstract class CameraSetupMixin {
    @Inject(method = "update", at = @At("TAIL"))
    private void vanta$applyLobbyCameraAfterSetup(CallbackInfo ci) {
        VantaLobbyWorld.applyCameraRotation();
    }

    // Local 1 is the target FOV modifier; it is stored once per branch (player or not).
    @ModifyVariable(method = "tickFov", at = @At("STORE"), index = 1)
    private float vanta$zoomFov(float fovModifier) {
        return ZoomFeature.isZooming() ? fovModifier * ZoomFeature.getZoomMultiplier() : fovModifier;
    }

    @ModifyConstant(method = "tickFov", constant = @Constant(floatValue = 0.5F))
    private float vanta$zoomSpeed(float value) {
        return ZoomFeature.getZoomSpeed();
    }
}
