package name.vantaclient.mixin;

import name.vantaclient.client.replay.CameraPath;
import name.vantaclient.client.replay.ReplayPlayer;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class ReplayFovMixin {
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void vanta$replayFov(float partialTick, CallbackInfoReturnable<Float> cir) {
        CameraPath.Key key = ReplayPlayer.get().camera(partialTick);
        if (key != null) cir.setReturnValue(key.fov());
    }
}
