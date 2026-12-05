package name.vantaclient.mixin;

import name.vantaclient.client.social.VantaPresence;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla builds a player's name tag from their display name, so the icon goes there too. */
@Mixin(Entity.class)
public abstract class EntityDisplayNameMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void vanta$icon(CallbackInfoReturnable<Component> cir) {
        if ((Object) this instanceof Player player && !cir.getReturnValue().getString().startsWith("\uE000")
                && VantaPresence.shows(player.getUUID())) {
            cir.setReturnValue(VantaPresence.withIcon(cir.getReturnValue()));
        }
    }
}
