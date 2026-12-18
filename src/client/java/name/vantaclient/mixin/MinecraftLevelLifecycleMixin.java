package name.vantaclient.mixin;

import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Releases the synthetic title level before Minecraft changes the real client level.
 *
 * The lobby temporarily swaps Minecraft.level during rendering, but LevelRenderer and
 * GameRenderer also retain their own level references. Vanilla clears/replaces those
 * references during world transitions. If the lobby survives that transition, the next
 * title-lobby frame can reinstall Minecraft.level while LevelRenderer.world is still null.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftLevelLifecycleMixin {
    @Inject(method = "setLevel", at = @At("HEAD"))
    private void vanta$stopLobbyBeforeJoiningWorld(ClientLevel level, CallbackInfo ci) {
        vanta$stopLobbyBeforeLevelChange();
    }

    @Inject(method = "clearClientLevel", at = @At("HEAD"))
    private void vanta$stopLobbyBeforeClearingWorld(Screen screen, CallbackInfo ci) {
        vanta$stopLobbyBeforeLevelChange();
    }

    @Unique
    private void vanta$stopLobbyBeforeLevelChange() {
        if (!VantaLobbyWorld.isActive()) return;

        java.util.logging.Logger.getLogger("VantaClient").info(
                "[lobby-lifecycle] Releasing synthetic title level before Minecraft changes client level");
        VantaLobbyWorld.stop();
    }
}
