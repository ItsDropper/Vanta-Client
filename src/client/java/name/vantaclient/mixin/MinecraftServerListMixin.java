package name.vantaclient.mixin;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaServersScreen;
import name.vantaclient.client.gui.VantaWorldsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Swaps vanilla's multiplayer screen for Vanta's server list. */
@Mixin(Minecraft.class)
public abstract class MinecraftServerListMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen vanta$serverList(Screen screen) {
        if (screen == null) return screen;
        boolean servers = screen.getClass() == JoinMultiplayerScreen.class;
        boolean worlds = screen.getClass() == SelectWorldScreen.class;
        if (!servers && !worlds) return screen;
        VantaClientPreferences preferences = VantaClientPreferences.get();
        if (servers && !preferences.vantaServerList) return screen;
        if (worlds && !preferences.vantaWorldList) return screen;
        Screen current = ((Minecraft) (Object) this).screen;
        Screen parent = current instanceof TitleScreen ? current : new TitleScreen();
        return servers ? new VantaServersScreen(parent) : new VantaWorldsScreen(parent);
    }
}
