package name.vantaclient.mixin;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.lobby.VantaLobbyScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scrolling on the title screen moves the lobby camera in and out. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerScrollMixin {
    @Inject(method = "onScroll", at = @At("HEAD"))
    private void vanta$lobbyZoom(long window, double xOffset, double yOffset, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.gui.screen() instanceof TitleScreen && client.level == null
                && VantaClientPreferences.get().titleStyle == VantaClientPreferences.TitleStyle.LOBBY) {
            VantaLobbyScene.scroll(yOffset);
        }
    }
}
