package name.vantaclient.mixin;

import name.vantaclient.client.render.CustomSky;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public class CustomSkyMixin {
    @Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
    private void vanta$hideSkyColor(CallbackInfo ci) {
        if (CustomSky.drewThisFrame()) ci.cancel();
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
    private void vanta$hideSunAndMoon(CallbackInfo ci) {
        if (CustomSky.hidesSun()) ci.cancel();
    }
}
