package name.vantaclient.mixin;

import name.vantaclient.client.replay.ReplayRecorder;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every play handler starts with this call. It only returns normally on the game thread, right before
 * the packet is applied, so what is recorded is exactly what the world saw, in the order it saw it.
 */
@Mixin(PacketUtils.class)
public class ReplayCaptureMixin {
    @Inject(method = "ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;"
            + "Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", at = @At("RETURN"))
    private static <T extends PacketListener> void vanta$capture(Packet<T> packet, T listener,
            PacketProcessor processor, CallbackInfo ci) {
        ReplayRecorder.onPacket(packet, listener);
    }

    /** While a replay is open over a live server, that server's packets wait their turn. */
    @Inject(method = "ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            at = @At("HEAD"))
    private static void vanta$holdLive(Packet<?> packet, PacketListener listener, PacketProcessor processor,
            CallbackInfo ci) {
        if (name.vantaclient.client.replay.ReplayHold.intercept(packet, listener)) {
            throw net.minecraft.server.RunningOnDifferentThreadException.RUNNING_ON_DIFFERENT_THREAD;
        }
    }
}
