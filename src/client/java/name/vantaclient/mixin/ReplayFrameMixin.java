package name.vantaclient.mixin;

import name.vantaclient.client.replay.ReplayExporter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Takes the exported frame before anything of the interface is drawn over the world. */
@Mixin(value = GameRenderer.class, priority = 900)
public abstract class ReplayFrameMixin {
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
    private void vanta$exportFrame(CallbackInfo ci) {
        ReplayExporter exporter = ReplayExporter.current();
        if (exporter != null) exporter.capture(Minecraft.getInstance().gameRenderer.mainRenderTarget());
    }
}
