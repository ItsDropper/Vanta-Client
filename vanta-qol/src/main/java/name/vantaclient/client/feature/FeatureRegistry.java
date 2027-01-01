package name.vantaclient.client.feature;

import java.util.List;

public class FeatureRegistry {

    public static final List<Feature> FEATURES = List.of(
            FullbrightFeature.INSTANCE,
            ZoomFeature.INSTANCE,
            MotionBlurFeature.INSTANCE,
            NametagUtilsFeature.INSTANCE,
            PerformanceOptimizerFeature.INSTANCE,
            TotemCounterFeature.INSTANCE,
            ArmorHudFeature.INSTANCE,
            SaturationFeature.INSTANCE,
            AnchorOptimizerFeature.INSTANCE,
            CrystalOptimizerFeature.INSTANCE,
            DebugHudFeature.INSTANCE,
            NoExplosionEffectsFeature.INSTANCE,
            LowFireFeature.INSTANCE,
            PotionEffectsFeature.INSTANCE,
            GroundFireHeightFeature.INSTANCE,
            FpsHudFeature.INSTANCE,
            PingHudFeature.INSTANCE,
            KeystrokesFeature.INSTANCE,
            CpsHudFeature.INSTANCE,
            ChatTimestampsFeature.INSTANCE,
            ChatToolsFeature.INSTANCE,
            VanillaHudFeature.INSTANCE,
            FlyBoostFeature.INSTANCE,
            OgAnimationsFeature.INSTANCE,
            DisableDoubleTapSprintFeature.INSTANCE,
            CrashPatchFeature.INSTANCE,
            LowShieldFeature.INSTANCE,
            ItemSizeFeature.INSTANCE,
            TotemPopFeature.INSTANCE,
            HitColorFeature.INSTANCE,
            ClearWeatherFeature.INSTANCE,
            CustomSkyFeature.INSTANCE,
            CooldownHudFeature.INSTANCE,
            PopCounterFeature.INSTANCE,
            FreelookFeature.INSTANCE,
            CrosshairFeature.INSTANCE,
            BlockHighlightFeature.INSTANCE,
            HitboxFeature.INSTANCE,
            DamageTintFeature.INSTANCE,
            TntTimerFeature.INSTANCE,
            NowPlayingFeature.INSTANCE,
            DurabilityWarningFeature.INSTANCE,
            WavyCapeFeature.INSTANCE,
            ReplayFeature.INSTANCE
    );

    public static void loadConfigs() {
        for (Feature feature : FEATURES) {
            feature.loadConfig();
        }
    }
}
