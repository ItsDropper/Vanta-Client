package name.vantaclient.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import name.vantaclient.client.platform.ClientPlatform;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.FeatureRegistry;
import name.vantaclient.client.integration.BuiltInIntegration;
import name.vantaclient.client.integration.VantaIntegrationDiscovery;
import name.vantaclient.client.init.Events;
import name.vantaclient.client.init.HudRegistration;
import name.vantaclient.client.init.Keybinds;
import name.vantaclient.client.init.FeatureKeybinds;
import name.vantaclient.client.init.VantaClientCommands;
import name.vantaclient.client.util.FarTerrainRenderer;

public class DropperUtilsClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {

		ClientPlatform.configure(FabricLoader.getInstance().getConfigDir(), true);
		DropperUtilsConfig.load();
		FeatureRegistry.loadConfigs();
		BuiltInIntegration.register();
		// Run after every mod's client initializer has had a chance to initialize its config.
		ClientTickEvents.START_CLIENT_TICK.register(client -> VantaIntegrationDiscovery.discover());

		name.vantaclient.client.hudeditor.HudElement.setSnapGridProvider(() -> {
			name.vantaclient.client.config.VantaClientPreferences preferences = name.vantaclient.client.config.VantaClientPreferences.get();
			return preferences.hudSnapToGrid ? preferences.hudGridSize : 0;
		});
		name.vantaclient.client.hudeditor.HudLayout.install(
				name.vantaclient.client.hudeditor.HudManager::getElements,
				name.vantaclient.client.hudeditor.HudManager::getLayoutRevision);
		Keybinds.register();
		FeatureKeybinds.register();
		name.vantaclient.client.init.ThirdPartyFeatureKeybinds.install();
		VantaClientCommands.register();
		HudRegistration.register();
		FarTerrainRenderer.register();
		Events.register();
		name.vantaclient.client.feature.GroundFireModel.register();
	}
}