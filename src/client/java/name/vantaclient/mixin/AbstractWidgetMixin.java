package name.vantaclient.mixin;

import name.vantaclient.client.gui.VantaSounds;
import name.vantaclient.client.gui.framework.UiSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lobby buttons use Vanta's click instead of vanilla's. Other screens keep the vanilla sound. */
@Mixin(AbstractWidget.class)
public abstract class AbstractWidgetMixin {
    @Inject(method = "playDownSound", at = @At("HEAD"), cancellable = true)
    private void vanta$lobbyClick(SoundManager soundManager, CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof TitleScreen) {
            VantaSounds.play(UiSound.CLICK);
            ci.cancel();
        }
    }
}
