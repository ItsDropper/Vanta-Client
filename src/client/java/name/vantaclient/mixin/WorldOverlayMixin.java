package name.vantaclient.mixin;

import name.vantaclient.client.render.WorldOverlays;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The end of the main world pass, where the camera transform and world depth are still in place. */
@Mixin(LevelRenderer.class)
public abstract class WorldOverlayMixin {
    @Shadow @Final private RenderBuffers renderBuffers;

    // The body of the frame graph's main pass; Minecraft leaves it with its intermediary name.
    @Inject(method = "lambda$addMainPass$0", at = @At("TAIL"))
    private void vanta$overlays(CallbackInfo ci) {
        WorldOverlays.render(renderBuffers.bufferSource());
    }
}
