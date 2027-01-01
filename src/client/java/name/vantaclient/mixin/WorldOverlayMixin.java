package name.vantaclient.mixin;

import name.vantaclient.client.render.WorldOverlays;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the overlays to the level's own feature queue, so they sort and depth test like the block outline. */
@Mixin(LevelRenderer.class)
public abstract class WorldOverlayMixin {
    @Inject(method = "submitFeatures", at = @At("TAIL"))
    private void vanta$overlays(LevelRenderState level, SubmitNodeCollector collector, boolean blockOutline,
            CallbackInfo ci) {
        WorldOverlays.render(collector, level.cameraRenderState.pos);
    }
}
