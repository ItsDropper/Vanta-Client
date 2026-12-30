package name.vantaclient.mixin;

import name.vantaclient.client.util.PopTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class PopEventMixin {
    // TAIL is only reached on the game thread; the network thread leaves early to reschedule.
    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void vanta$countPop(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        Entity entity = packet.getEntity(client.level);
        if (!(entity instanceof Player player)) return;
        if (packet.getEventId() == EntityEvent.PROTECTED_FROM_DEATH) {
            PopTracker.popped(player.getUUID(),
                    player == client.player ? "You" : player.getName().getString());
        } else if (packet.getEventId() == EntityEvent.DEATH) {
            PopTracker.died(player.getUUID());
        }
    }
}
