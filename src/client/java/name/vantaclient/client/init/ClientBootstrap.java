package name.vantaclient.client.init;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.*;
import name.vantaclient.client.util.SprintSneakToggles;

/** Shared feature/config initialization used by every supported loader. */
public final class ClientBootstrap {
    private ClientBootstrap() {}

    public static void initializeFeatures() {
        FullbrightFeature.INSTANCE.setEnabled(DropperUtilsConfig.get().fullbright);
        ZoomFeature.INSTANCE.setEnabled(DropperUtilsConfig.get().zoom);
        MotionBlurFeature.INSTANCE.setEnabled(DropperUtilsConfig.get().motionBlur);
        TotemCounterFeature.INSTANCE.setEnabled(DropperUtilsConfig.get().totemCounter);
        ArmorHudFeature.INSTANCE.setEnabled(DropperUtilsConfig.get().armorHud);
        SaturationFeature.INSTANCE.setEnabled(DropperUtilsConfig.get().saturation);
        DebugHudFeature.INSTANCE.setEnabled(DropperUtilsConfig.get().debugHud);
        PotionEffectsFeature.INSTANCE.setEnabled(DropperUtilsConfig.get().potionEffects);
        FpsHudFeature.INSTANCE.loadConfig();
        PingHudFeature.INSTANCE.loadConfig();
        KeystrokesFeature.INSTANCE.loadConfig();
        CpsHudFeature.INSTANCE.loadConfig();
        LowShieldFeature.INSTANCE.loadConfig();
        ItemSizeFeature.INSTANCE.loadConfig();
        TotemPopFeature.INSTANCE.loadConfig();
        HitColorFeature.INSTANCE.loadConfig();
        ClearWeatherFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.CustomSkyFeature.INSTANCE.loadConfig();
        CooldownHudFeature.INSTANCE.loadConfig();
        PopCounterFeature.INSTANCE.loadConfig();
        FreelookFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.CrosshairFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.BlockHighlightFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.HitboxFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.DamageTintFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.TntTimerFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.NowPlayingFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.DurabilityWarningFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.WavyCapeFeature.INSTANCE.loadConfig();
        name.vantaclient.client.feature.ReplayFeature.INSTANCE.loadConfig();
        SprintSneakToggles.load();
    }
}
