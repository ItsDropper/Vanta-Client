package name.vantaclient.mixin;

import name.vantaclient.client.util.FreelookCamera;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Camera.class)
public abstract class FreelookCameraMixin {
    @ModifyVariable(method = "setRotation", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private float vanta$yaw(float yaw) {
        return FreelookCamera.active() ? FreelookCamera.yaw() : yaw;
    }

    @ModifyVariable(method = "setRotation", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private float vanta$pitch(float pitch) {
        return FreelookCamera.active() ? FreelookCamera.pitch() : pitch;
    }
}
