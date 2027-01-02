package name.vantaclient.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import name.vantaclient.client.replay.ReplayExporter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An export runs as fast as the computer can, also in the background and with a frame limit set. */
@Mixin(FramerateLimitTracker.class)
public abstract class ReplayFramerateMixin {
    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
    private void vanta$exportUnlimited(CallbackInfoReturnable<Integer> cir) {
        if (ReplayExporter.current() != null) cir.setReturnValue(260);
    }
}
