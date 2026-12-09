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
		name.vantaclient.client.gui.framework.UiPreferences.install(new name.vantaclient.client.gui.framework.UiPreferences() {
			@Override public int accent() { return name.vantaclient.client.config.VantaClientPreferences.get().accent.color(); }
			@Override public boolean light() { return name.vantaclient.client.config.VantaClientPreferences.get().lightMode; }
			@Override public void playSound(name.vantaclient.client.gui.framework.UiSound sound) { name.vantaclient.client.gui.VantaSounds.play(sound); }
			@Override public boolean animations() { return name.vantaclient.client.config.VantaClientPreferences.get().animations; }
			@Override public double panelOpacity() { return name.vantaclient.client.config.VantaClientPreferences.get().panelOpacity; }
		});
		name.vantaclient.client.feature.MotionBlurFeature.setRendererReset(
				name.vantaclient.client.render.MotionBlurRenderer::reset);
		BuiltInIntegration.register();
		name.vantaclient.client.hudpack.VantaHudPack.register();
		// Run after every mod's client initializer has had a chance to initialize its config.
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			name.vantaclient.api.VantaClientApi.initializeModuleRuntime(client::execute);
			VantaIntegrationDiscovery.discover();
		});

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