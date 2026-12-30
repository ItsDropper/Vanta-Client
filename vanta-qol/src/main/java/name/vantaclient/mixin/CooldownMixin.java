package name.vantaclient.mixin;

import name.vantaclient.client.util.CooldownTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemCooldowns.class)
public abstract class CooldownMixin {
    @Inject(method = "addCooldown(Lnet/minecraft/resources/Identifier;I)V", at = @At("TAIL"))
    private void vanta$started(Identifier group, int ticks, CallbackInfo ci) {
        if (vanta$isLocalPlayer()) CooldownTracker.started(group, ticks);
    }

    @Inject(method = "removeCooldown", at = @At("TAIL"))
    private void vanta$cleared(Identifier group, CallbackInfo ci) {
        if (vanta$isLocalPlayer()) CooldownTracker.cleared(group);
    }

    // The integrated server keeps its own cooldowns on another thread; only the screen's copy counts.
    private boolean vanta$isLocalPlayer() {
        Minecraft client = Minecraft.getInstance();
        return client.isSameThread() && client.player != null && (Object) this == client.player.getCooldowns();
    }
}
