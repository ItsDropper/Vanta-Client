package name.vantaclient.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import name.vantaclient.client.render.CustomSky;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public class CustomSkyMixin {
    @Shadow @Final private RenderTarget renderTarget;
    @Unique private boolean vanta$drawn;

    /** The sky is one render pass, so the custom sky goes in before it opens and replaces the sky colour. */
    @Inject(method = "render", at = @At("HEAD"))
    private void vanta$drawCustomSky(GpuBufferSlice fog, SkyRenderState state, CallbackInfo ci) {
        vanta$drawn = state.skybox == DimensionType.Skybox.OVERWORLD && CustomSky.render(renderTarget,
                ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).vanta$resourcePool());
    }

    @Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
    private void vanta$hideSkyColor(CallbackInfo ci) {
        if (vanta$drawn) ci.cancel();
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
    private void vanta$hideSunAndMoon(CallbackInfo ci) {
        if (CustomSky.hidesSun()) ci.cancel();
    }
}
