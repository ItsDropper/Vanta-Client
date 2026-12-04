package name.vantaclient.mixin;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaServersScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Swaps vanilla's multiplayer screen for Vanta's server list. */
@Mixin(Minecraft.class)
public abstract class MinecraftServerListMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen vanta$serverList(Screen screen) {
        if (screen == null || screen.getClass() != JoinMultiplayerScreen.class) return screen;
        if (!VantaClientPreferences.get().vantaServerList) return screen;
        Screen current = ((Minecraft) (Object) this).screen;
        Screen parent = current instanceof TitleScreen ? current : new TitleScreen();
        return new VantaServersScreen(parent);
    }
}
