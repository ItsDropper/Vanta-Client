package name.vantaclient.mixin;

import name.vantaclient.client.feature.ClearWeatherFeature;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only the client's copy of the world is changed, so weather still works as before for the game. */
@Mixin(Level.class)
public abstract class WeatherMixin {
    @Inject(method = {"getRainLevel", "getThunderLevel"}, at = @At("HEAD"), cancellable = true)
    private void vanta$clearSky(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (ClearWeatherFeature.INSTANCE.isEnabled() && (Object) this instanceof ClientLevel) {
            cir.setReturnValue(0.0f);
        }
    }
}
