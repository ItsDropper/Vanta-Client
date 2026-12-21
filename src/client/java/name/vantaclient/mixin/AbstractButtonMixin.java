package name.vantaclient.mixin;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaMenuStyle;
import name.vantaclient.client.gui.VantaPauseUi;
import name.vantaclient.client.gui.VantaWidgetStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies transparent Vanta surfaces only to title-screen buttons. */
@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void vanta$renderTitleSurface(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (VantaPauseUi.owns(this)) {
            ci.cancel();
            return;
        }
        if (!(Minecraft.getInstance().gui.screen() instanceof TitleScreen)) {
            if (Minecraft.getInstance().gui.screen() != null && VantaClientPreferences.get().vantaWidgets) {
                VantaWidgetStyle.renderButton(graphics, (AbstractButton) (Object) this);
                ci.cancel();
            }
            return;
        }
        if (VantaClientPreferences.get().titleStyle == VantaClientPreferences.TitleStyle.VANILLA) return;
        VantaMenuStyle.renderButtonSurface(graphics, (AbstractButton) (Object) this);
        ci.cancel();
    }
}
