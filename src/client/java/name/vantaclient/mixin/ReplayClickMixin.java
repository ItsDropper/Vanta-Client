package name.vantaclient.mixin;

import name.vantaclient.client.replay.ReplayPlayer;
import name.vantaclient.client.replay.ReplayTools;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In a replay the mouse buttons edit the scene. */
@Mixin(Minecraft.class)
public abstract class ReplayClickMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void vanta$replayBreak(CallbackInfoReturnable<Boolean> cir) {
        if (!ReplayPlayer.get().active()) return;
        ReplayTools.leftClick();
        cir.setReturnValue(false);
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void vanta$replayPlace(CallbackInfo ci) {
        if (!ReplayPlayer.get().active()) return;
        ReplayTools.rightClick();
        ci.cancel();
    }

    @Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
    private void vanta$replayPick(CallbackInfo ci) {
        if (!ReplayPlayer.get().active()) return;
        ReplayTools.pick();
        ci.cancel();
    }
}
