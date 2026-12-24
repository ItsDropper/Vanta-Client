package name.vantaclient.mixin;

import name.vantaclient.client.integration.net.VantaRemoteSessionManager;
import name.vantaclient.client.gui.compose.VantaCompose;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps a hosted singleplayer server ticking when its host opens the pause menu
 * or another screen. Without this, the host's integrated server pauses while
 * remote guests remain connected to the relay.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @org.spongepowered.asm.mixin.Unique
    private static int vanta$syncedBlur = -1;

    @Inject(method = "extractBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void vanta$useComposeBackdropBlur(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if ((Object) this instanceof VantaCompose.Screen) {
            // Vanta queues its blur after the complete vanilla screen background.
            // Suppress vanilla's earlier option-gated marker to avoid a second blur.
            ci.cancel();
        }
    }

    @Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V", at = @At("HEAD"), cancellable = true)
    private void vanta$menuShade(GuiGraphicsExtractor graphics, int x, int y, int width, int height, CallbackInfo ci) {
        if ((Object) this instanceof VantaCompose.Screen || !name.vantaclient.client.config.VantaClientPreferences.get().vantaWidgets) return;
        name.vantaclient.client.gui.VantaWidgetStyle.renderMenuShade(graphics, x, y, width, height);
        ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void vanta$flushGuiVectorFallback(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                                float partialTick, CallbackInfo ci) {
        name.vantaclient.client.gui.nvg.NanoVgContext.flush(graphics);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void vanta$lobbyBehindMenu(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        net.minecraft.client.gui.screens.Screen screen = (net.minecraft.client.gui.screens.Screen) (Object) this;
        if (screen instanceof net.minecraft.client.gui.screens.TitleScreen
                || screen instanceof name.vantaclient.client.gui.lobby.VantaLobbyBackdrop) return;
        if (name.vantaclient.client.gui.lobby.VantaLobbyWorld.showsLobby(screen)) {
            name.vantaclient.client.gui.lobby.VantaLobbyScene.update(mouseX, mouseY, screen.width, screen.height);
        }
    }

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void vanta$markGlassBackdrop(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                         float partialTick, CallbackInfo ci) {
        if (!((Object) this instanceof VantaCompose.Screen)
                && name.vantaclient.client.config.VantaClientPreferences.get().vantaWidgets) {
            name.vantaclient.client.gui.VantaWidgetStyle.renderHeaderAccent(graphics, (net.minecraft.client.gui.screens.Screen) (Object) this);
        }
        if ((Object) this instanceof VantaCompose.Screen) {
            var preferences = name.vantaclient.client.config.VantaClientPreferences.get();
            var blurriness = net.minecraft.client.Minecraft.getInstance().options.menuBackgroundBlurriness();
            // The blur strength is the game's own "Menu Background Blur" value, set from Vanta's slider.
            // Whichever side the player changed last wins, so vanilla's own slider keeps working too.
            if (vanta$syncedBlur >= 0 && blurriness.get() != vanta$syncedBlur && preferences.menuBlurStrength == vanta$syncedBlur) {
                preferences.menuBlurStrength = blurriness.get();
                name.vantaclient.client.config.VantaClientPreferences.save();
            } else if (blurriness.get() != preferences.menuBlurStrength) {
                blurriness.set(preferences.menuBlurStrength);
            }
            vanta$syncedBlur = preferences.menuBlurStrength;
            if (preferences.menuBlur && preferences.menuBlurStrength > 0) graphics.blurBeforeThisStratum();
        }
    }

    @Inject(method = "isPauseScreen", at = @At("HEAD"), cancellable = true)
    private void vanta$keepRemoteHostTicking(CallbackInfoReturnable<Boolean> cir) {
        if (VantaRemoteSessionManager.isHosting()) {
            cir.setReturnValue(false);
        }
    }
}
