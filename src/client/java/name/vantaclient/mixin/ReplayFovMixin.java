package name.vantaclient.mixin;

import name.vantaclient.client.replay.CameraPath;
import name.vantaclient.client.replay.ReplayPlayer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class ReplayFovMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void vanta$replayFov(Camera camera, float partialTick, boolean useSetting,
            CallbackInfoReturnable<Float> cir) {
        CameraPath.Key key = useSetting ? ReplayPlayer.get().camera(partialTick) : null;
        if (key != null) cir.setReturnValue(key.fov());
    }
}
