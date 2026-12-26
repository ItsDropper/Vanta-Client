package name.vantaclient.mixin;

import name.vantaclient.client.hudpack.TickRate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Feeds the TPS HUD. The tail is only reached on the client thread, after the time is applied. */
@Mixin(ClientPacketListener.class)
public abstract class ServerTimeMixin {
    @Inject(method = "handleSetTime", at = @At("TAIL"))
    private void vantaclient$sampleTickRate(CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var rate = level.tickRateManager();
        TickRate.onTimeUpdate(level.getGameTime(), rate.tickrate(), rate.isFrozen());
    }
}
