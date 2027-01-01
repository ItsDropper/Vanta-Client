package name.vantaclient.mixin;

import name.vantaclient.client.render.CustomSky;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public class CustomSkyMixin {
    /** The sky colour is down and the sun is not yet: the custom sky goes in between. */
    @Inject(method = "renderSkyDisc", at = @At("TAIL"))
    private void vanta$drawCustomSky(CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        CustomSky.render(client.gameRenderer.mainRenderTarget(),
                ((GameRendererAccessor) client.gameRenderer).vanta$resourcePool());
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
    private void vanta$hideSunAndMoon(CallbackInfo ci) {
        if (CustomSky.hidesSun()) ci.cancel();
    }
}
