package name.vantaclient.mixin;

import name.vantaclient.client.replay.ReplayPlayer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The replay viewer has no player list entry, so its spectator mode is stated here. */
@Mixin(AbstractClientPlayer.class)
public abstract class ReplayViewerMixin {
    @Inject(method = "gameMode", at = @At("HEAD"), cancellable = true)
    private void vanta$spectate(CallbackInfoReturnable<GameType> cir) {
        if (((AbstractClientPlayer) (Object) this).getId() == ReplayPlayer.VIEWER_ID) {
            cir.setReturnValue(GameType.SPECTATOR);
        }
    }
}
