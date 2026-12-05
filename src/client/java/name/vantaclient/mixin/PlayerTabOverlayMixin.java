package name.vantaclient.mixin;

import name.vantaclient.client.social.VantaPresence;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts the Vanta icon in front of other Vanta users' names in the tab list. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void vanta$icon(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        if (VantaPresence.shows(info.getProfile().id())) cir.setReturnValue(VantaPresence.withIcon(cir.getReturnValue()));
    }
}
