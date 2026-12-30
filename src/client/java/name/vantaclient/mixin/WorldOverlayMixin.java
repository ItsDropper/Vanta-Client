package name.vantaclient.mixin;

import name.vantaclient.client.render.WorldOverlays;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Where Minecraft collects its own debug lines, so ours are batched and drawn with them. */
@Mixin(DebugRenderer.class)
public abstract class WorldOverlayMixin {
    @Inject(method = "emitGizmos", at = @At("HEAD"))
    private void vanta$overlays(Frustum frustum, double x, double y, double z, float partialTick, CallbackInfo ci) {
        WorldOverlays.emit(frustum, partialTick);
    }
}
