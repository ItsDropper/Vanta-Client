package name.vantaclient.mixin;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaServersScreen;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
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
@Mixin(net.minecraft.client.gui.Gui.class)
public abstract class MinecraftServerListMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen vanta$serverList(Screen screen) {
        Screen result = vanta$swap(screen);
        VantaLobbyWorld.noteNextScreen(result);
        return result;
    }

    private Screen vanta$swap(Screen screen) {
        if (screen == null) return screen;
        if (screen.getClass() == net.minecraft.client.gui.screens.achievement.StatsScreen.class) {
            if (!VantaClientPreferences.get().vantaStatsScreen) return screen;
            Screen from = ((net.minecraft.client.gui.Gui) (Object) this).screen();
            return new name.vantaclient.client.gui.VantaStatsScreen(from);
        }
        Screen options = name.vantaclient.client.gui.VantaSettingsPages.replacement(screen, ((net.minecraft.client.gui.Gui) (Object) this).screen());
        if (options != null) return options;
        boolean servers = screen.getClass() == JoinMultiplayerScreen.class;
        boolean worlds = screen.getClass() == SelectWorldScreen.class;
        if (!servers && !worlds) return screen;
        VantaClientPreferences preferences = VantaClientPreferences.get();
        if (servers && !preferences.vantaServerList) return screen;
        if (worlds && !preferences.vantaWorldList) return screen;
        Screen current = ((net.minecraft.client.gui.Gui) (Object) this).screen();
        Screen parent = current instanceof TitleScreen ? current : new TitleScreen();
        return servers ? new VantaServersScreen(parent) : new VantaWorldsScreen(parent);
    }
}
