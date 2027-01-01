package name.vantaclient.client.init;

import name.vantaclient.client.feature.*;
import name.vantaclient.client.platform.ClientPlatform;
import name.vantaclient.client.integration.net.VantaRemoteSessionManager;
import name.vantaclient.client.init.Keybinds;
import name.vantaclient.client.init.FeatureKeybinds;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.gui.VantaSettingsScreen;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.util.AnchorPrediction;
import name.vantaclient.client.util.CooldownTracker;
import name.vantaclient.client.util.FreelookCamera;
import name.vantaclient.client.util.HitTint;
import name.vantaclient.client.util.PopTracker;
import name.vantaclient.client.util.AnchorOptimizer;
import name.vantaclient.client.util.ClientPerformanceMetrics;
import name.vantaclient.client.hud.HudPerformanceCache;
import name.vantaclient.client.hud.ClickRateTracker;
import name.vantaclient.client.hudeditor.HudManager;
import name.vantaclient.client.util.ExplosionEffects;
import name.vantaclient.client.util.FarViewController;
import name.vantaclient.client.util.FarTerrainRenderer;
import name.vantaclient.client.util.SprintSneakToggles;
import name.vantaclient.client.util.AdaptiveEntityDistanceController;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;

/** Loader-neutral per-tick gameplay and presentation work. */
public final class ClientTickHandler {
    private ClientTickHandler() {}

    public static void tick(Minecraft client) {
        if (CpsHudFeature.INSTANCE.isEnabled() || HudEditorFeature.INSTANCE.isEnabled()
                        || PerformanceOptimizerFeature.INSTANCE.isEnabled()) {
                    ClickRateTracker.refreshSnapshot();
                }
        
                if (PerformanceOptimizerFeature.INSTANCE.isEnabled()) {
                    HudPerformanceCache.tick(client);
                }
        
                if (ClientPlatform.isFabric()) {
                    FarViewController.tick(client);
                    FarTerrainRenderer.tick(client);
                }
                VantaNotificationManager.tick();
                MemoryAdviceService.tick(client);
                MenuHintService.tick(client);
                PlayTimeService.tick(client);
                FpsAdviceService.tick(client);
                FlyBoostFeature.tick(client);
                DisableDoubleTapSprintFeature.tick(client);
        
                boolean captureActive = Keybinds.isCaptureActive();
                boolean gameplayInputAllowed = client.screen == null && !captureActive;
        
                if (Keybinds.fullbrightKey.consumeClick() && gameplayInputAllowed) {
                    FullbrightFeature.INSTANCE.toggle();
                }
                if (Keybinds.guiKey.consumeClick() && gameplayInputAllowed) {
                    client.setScreen(new VantaSettingsScreen(null));
                }
        
                ZoomFeature.INSTANCE.tick(Keybinds.zoomKey, !gameplayInputAllowed);
                if (Keybinds.sprintToggleKey.consumeClick() && gameplayInputAllowed) {
                    SprintSneakToggles.toggleSprint();
                }
                if (Keybinds.sneakToggleKey.consumeClick() && gameplayInputAllowed) {
                    SprintSneakToggles.toggleSneak();
                }
                SprintSneakToggles.tick(client);
                FreelookCamera.tick(client, Keybinds.freelookKey, gameplayInputAllowed);
                name.vantaclient.client.util.media.NowPlayingService.tick(
                        name.vantaclient.client.feature.NowPlayingFeature.INSTANCE.isEnabled(),
                        name.vantaclient.client.feature.NowPlayingFeature.INSTANCE::isEnabled);
                media(Keybinds.mediaPlayPauseKey, name.vantaclient.client.util.media.NowPlayingService.Command.PLAY_PAUSE);
                media(Keybinds.mediaNextKey, name.vantaclient.client.util.media.NowPlayingService.Command.NEXT);
                media(Keybinds.mediaPreviousKey, name.vantaclient.client.util.media.NowPlayingService.Command.PREVIOUS);
                CooldownTracker.tick(client);
                PopTracker.tick(client);
                HitTint.tick(client);
                cycleProfile(Keybinds.nextProfileKey, 1, gameplayInputAllowed);
                cycleProfile(Keybinds.previousProfileKey, -1, gameplayInputAllowed);
                AdaptiveEntityDistanceController.tick(client);
                FeatureKeybinds.tick(gameplayInputAllowed);
                ThirdPartyFeatureKeybinds.tick(gameplayInputAllowed);
        
                if (client.player != null) {
        
                    ItemStack main = client.player.getMainHandItem();
                    ItemStack off = client.player.getOffhandItem();
        
                    if (main.is(Items.RESPAWN_ANCHOR)
                            || off.is(Items.RESPAWN_ANCHOR)
                            || main.is(Items.GLOWSTONE)
                            || off.is(Items.GLOWSTONE)) {
        
                        AnchorOptimizer.wakeUp();
        
                    }
        
                }
        
                AnchorOptimizer.tick();
                AnchorPrediction.tick();
                ExplosionEffects.tick();
                name.vantaclient.client.replay.ReplayControls.tick(client, gameplayInputAllowed);
                HudManager.refreshVisibleElements();
    }

    /** Switches to the next or previous saved profile and says which one is now active. */
    private static void cycleProfile(net.minecraft.client.KeyMapping key, int direction, boolean inputAllowed) {
        boolean pressed = false;
        while (key.consumeClick()) pressed = true;
        if (!pressed || !inputAllowed) return;
        if (ProfileManager.list().isEmpty()) {
            VantaNotificationManager.info("No profiles", "Save a profile in the menu first.");
            return;
        }
        ProfileManager.Profile applied = ProfileManager.cycle(direction);
        if (applied == null) {
            VantaNotificationManager.error("Profile not applied", "The profile could not be read.");
        } else {
            VantaNotificationManager.success("Profile applied", applied.name() + " is now active.");
        }
    }

    private static void media(net.minecraft.client.KeyMapping key,
            name.vantaclient.client.util.media.NowPlayingService.Command command) {
        if (key == null) return;
        while (key.consumeClick()) {
            if (name.vantaclient.client.feature.NowPlayingFeature.INSTANCE.isEnabled()) {
                name.vantaclient.client.util.media.NowPlayingService.send(command);
            }
        }
    }
}
