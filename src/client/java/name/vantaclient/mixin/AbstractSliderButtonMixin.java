package name.vantaclient.mixin;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaWidgetStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanta look for vanilla sliders on screens Vanta does not replace. */
@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin {
    @Shadow
    protected double value;

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void vanta$slider(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (name.vantaclient.client.gui.VantaPauseUi.owns(this)) {
            ci.cancel();
            return;
        }
        if (Minecraft.getInstance().gui.screen() == null || !VantaClientPreferences.get().vantaWidgets) return;
        VantaWidgetStyle.renderSlider(graphics, (AbstractSliderButton) (Object) this, value);
        ci.cancel();
    }
}
