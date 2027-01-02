package name.vantaclient.mixin;

import name.vantaclient.client.replay.ReplayHold;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a replay is open over a live server, that server's queued packets wait their turn. */
@Mixin(targets = "net.minecraft.network.PacketProcessor$ListenerAndPacket")
public class ReplayHoldMixin {
    @Shadow @Final private PacketListener listener;
    @Shadow @Final private Packet<?> packet;

    @Inject(method = "handle()V", at = @At("HEAD"), cancellable = true)
    private void vanta$holdLive(CallbackInfo ci) {
        if (ReplayHold.intercept(packet, listener)) ci.cancel();
    }
}
