package name.vantaclient.mixin;

import name.vantaclient.client.replay.CameraPath;
import name.vantaclient.client.replay.ReplayPlayer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class ReplayCameraMixin {
    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void vanta$replayPath(CallbackInfo ci) {
        CameraPath.Key key = ReplayPlayer.get()
                .camera(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        if (key == null) return;
        CameraAccessor camera = (CameraAccessor) this;
        camera.vanta$setRotation(key.yaw(), key.pitch());
        camera.vanta$setPosition(key.x(), key.y(), key.z());
    }
}
