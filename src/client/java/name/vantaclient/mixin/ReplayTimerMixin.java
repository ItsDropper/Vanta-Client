package name.vantaclient.mixin;

import name.vantaclient.client.replay.ReplayExporter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** During an export the video's clock drives the game, not the computer's. */
@Mixin(targets = "net.minecraft.client.DeltaTracker$Timer")
public abstract class ReplayTimerMixin {
    @Inject(method = "advanceTime", at = @At("HEAD"), cancellable = true)
    private void vanta$exportClock(long now, boolean advanceGameTime, CallbackInfoReturnable<Integer> cir) {
        ReplayExporter exporter = ReplayExporter.current();
        if (exporter != null) cir.setReturnValue(advanceGameTime ? exporter.advance() : 0);
    }

    @Inject(method = "getGameTimeDeltaPartialTick", at = @At("HEAD"), cancellable = true)
    private void vanta$exportPartial(boolean ignoreFreeze, CallbackInfoReturnable<Float> cir) {
        ReplayExporter exporter = ReplayExporter.current();
        if (exporter != null) cir.setReturnValue(exporter.partial());
    }
}
