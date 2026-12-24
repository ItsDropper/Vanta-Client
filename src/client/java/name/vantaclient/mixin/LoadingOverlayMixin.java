package name.vantaclient.mixin;

import name.vantaclient.client.gui.VantaLoadingScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces vanilla's Mojang-logo loading screen with Vanta's. Vanilla keeps owning the reload
 * lifecycle, fade timing and completion callback; this only paints on top of it.
 */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
    @Shadow private float currentProgress;
    @Shadow private long fadeOutStart;

    /**
     * Vanilla holds the Mojang-branded overlay for a second after loading and then fades it, which
     * would flash its logo and red background around Vanta's screen. Jumping the fade clock to its
     * end hides the overlay the frame after loading completes; the title screen's own intro does
     * the easing instead.
     */
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void vanta$skipBrandedFade(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (fadeOutStart >= 0L) {
            fadeOutStart = Math.min(fadeOutStart, System.nanoTime() / 1_000_000L - 2000L);
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void vanta$paintLoadingScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        VantaLoadingScreen.render(graphics, currentProgress, fadeOutStart);
    }
}
