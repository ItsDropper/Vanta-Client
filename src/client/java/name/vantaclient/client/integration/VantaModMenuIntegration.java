package name.vantaclient.client.integration;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.VantaClientApi;
import name.vantaclient.client.gui.VantaSettingsScreen;
import net.minecraft.client.gui.screens.Screen;

import java.util.LinkedHashMap;
import java.util.Map;

/** Optional Mod Menu entrypoint; Mod Menu is not a required runtime dependency. */
public final class VantaModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return VantaSettingsScreen::new;
    }

    /**
     * Gives mods that registered settings or features with Vanta (and have no config screen of
     * their own) a Mod Menu button that opens their page in Vanta.
     */
    @Override
    public Map<String, ConfigScreenFactory<?>> getProvidedConfigScreenFactories() {
        Map<String, ConfigScreenFactory<?>> factories = new LinkedHashMap<>();
        Map<String, Object> ownScreens;
        try {
            ownScreens = ModConfigDiscovery.discover();
        } catch (RuntimeException | LinkageError failure) {
            return factories;
        }
        for (ModDescriptor descriptor : VantaClientApi.getRegisteredMods()) {
            String id = descriptor.id();
            if (id.equals(BuiltInFeatures.OWNER) || ownScreens.containsKey(id)) continue;
            if (descriptor.settings().isEmpty() && descriptor.features().isEmpty()) continue;
            ConfigScreenFactory<VantaSettingsScreen> factory =
                    parent -> VantaSettingsScreen.forIntegration(parent, id);
            factories.put(id, factory);
        }
        return factories;
    }

    public static Screen openModsScreen(Screen parent) {
        return ModMenuApi.createModsScreen(parent);
    }
}
