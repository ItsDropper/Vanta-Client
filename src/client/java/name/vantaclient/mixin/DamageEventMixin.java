package name.vantaclient.mixin;

import name.vantaclient.client.hudpack.CombatTracker;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the combo and reach HUDs which hits the server accepted. */
@Mixin(ClientPacketListener.class)
public abstract class DamageEventMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void vantaclient$confirmHit(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        CombatTracker.onDamage(packet.entityId(), packet.sourceCauseId());
    }
}
