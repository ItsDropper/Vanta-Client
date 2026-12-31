package name.vantaclient.client.integration;

import name.vantaclient.api.feature.FeatureDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.*;
import name.vantaclient.client.util.AdaptiveEntityDistanceController;
import name.vantaclient.client.util.HitTint;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.HashSet;

/**
 * Describes every built-in feature and its settings as API descriptors. This is the single
 * definition of the built-in settings: the Mods page, the legacy click GUI and the HUD editor all
 * read it through the feature registry. Defaults come from {@link DropperUtilsConfig#defaults()},
 * never from the live configuration.
 */
public final class BuiltInFeatures {
    public static final String OWNER = "dropperutils";

    private BuiltInFeatures() {}

    /** Registry id for a built-in feature, stable across releases. */
    public static String idOf(Feature feature) {
        String base = feature.getName().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return base.isEmpty() ? "feature" : base;
    }

    public static List<FeatureDescriptor> create() {
        DropperUtilsConfig d = DropperUtilsConfig.defaults();
        List<FeatureDescriptor> result = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (Feature feature : FeatureRegistry.FEATURES) {
            String id = idOf(feature);
            String unique = id;
            for (int n = 2; !used.add(unique); n++) unique = id + "_" + n;
            FeatureDescriptor.Builder builder = FeatureDescriptor.builder(OWNER, unique, feature.getName())
                    .description(feature.getDescription())
                    .icon(feature.getIconResource())
                    .category(categoryLabel(feature.getCategory()))
                    .toggle(feature::isEnabled, enabled -> {
                        feature.setEnabled(enabled);
                        feature.saveConfig();
                        DropperUtilsConfig.save();
                    });
            for (SettingDefinition<?> setting : settingsOf(feature, d)) builder.setting(setting);
            result.add(builder.build());
        }
        return List.copyOf(result);
    }

    private static String categoryLabel(Category category) {
        return switch (category) {
            case HUD -> "HUD";
            case VISUAL -> "Visual";
            case COMBAT -> "Combat";
            case MISC -> "Misc";
        };
    }

    private static final java.util.Map<String, String> DESCRIPTIONS = java.util.Map.ofEntries(
            java.util.Map.entry("adaptive_entity_distance", "Lowers entity render distance when the frame rate drops."),
            java.util.Map.entry("minimum_entity_distance", "The lowest entity distance adaptive mode may drop to."),
            java.util.Map.entry("nameplate_scale", "Size of nameplates above players and mobs."),
            java.util.Map.entry("hide_player_nameplates", "Hides nameplates above other players."),
            java.util.Map.entry("timestamp_format", "How the time is written in front of chat messages."),
            java.util.Map.entry("merge_repeated_lines", "Shows identical lines in a row once, with a count."),
            java.util.Map.entry("chat_history", "How many chat lines Minecraft keeps. Vanilla keeps 100."),
            java.util.Map.entry("animation_profile", "Which 1.8-style animation set to use."),
            java.util.Map.entry("flight_multiplier", "Speed multiplier for creative flight in singleplayer."),
            java.util.Map.entry("zoom_fov", "Field of view while zoomed. Lower is closer."),
            java.util.Map.entry("zoom_speed", "How quickly the view zooms in and out."),
            java.util.Map.entry("scroll_strength", "How much each scroll step changes the zoom."),
            java.util.Map.entry("smooth_zoom", "Eases the zoom instead of snapping."),
            java.util.Map.entry("shutter_length", "How long the virtual shutter stays open. 35% is subtle, 100% is cinematic."),
            java.util.Map.entry("fire_height", "How far the fire overlay is lowered on screen."),
            java.util.Map.entry("hide_fire_overlay", "Removes the fire overlay completely."),
            java.util.Map.entry("flame_height", "Height of flames on the ground."),
            java.util.Map.entry("brightness", "How bright dark areas appear."),
            java.util.Map.entry("minimum_light", "The darkest light level that can still show."),
            java.util.Map.entry("prediction_timeout", "How long an anchor prediction stays valid."),
            java.util.Map.entry("prediction_range", "How far from you anchors are predicted."),
            java.util.Map.entry("explosion_preview", "Shows where an anchor explosion would reach."),
            java.util.Map.entry("explosion_particles", "Removes explosion particles."),
            java.util.Map.entry("explosion_smoke", "Removes explosion smoke."),
            java.util.Map.entry("shield_drop", "How far the shield is lowered."),
            java.util.Map.entry("held_item_scale", "Size of the items in your hands."),
            java.util.Map.entry("held_item_height", "Moves your held items up or down."),
            java.util.Map.entry("totem_animation_size", "Size of the totem animation. 0% hides it."),
            java.util.Map.entry("hide_totem_particles", "Removes the particles around a popped totem."),
            java.util.Map.entry("hit_tint", "Color of the flash."),
            java.util.Map.entry("hit_tint_strength", "How strong the flash is. Minecraft uses 30%."));

    private static String describe(String id) { return DESCRIPTIONS.getOrDefault(id, ""); }

    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
    private static double clamp(double value, double min, double max) { return Math.max(min, Math.min(max, value)); }

    private static SettingDefinition<Integer> whole(String id, String name, int def, int min, int max,
            String unit, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
        return SettingDefinition.integer(id, name, describe(id), clamp(def, min, max), min, max,
                get::getAsInt, set::accept).unit(unit);
    }

    private static SettingDefinition<Double> decimal(String id, String name, double def, double min,
            double max, String unit, java.util.function.DoubleSupplier get,
            java.util.function.DoubleConsumer set) {
        return SettingDefinition.decimal(id, name, describe(id), clamp(def, min, max), min, max,
                get::getAsDouble, set::accept).unit(unit);
    }

    private static SettingDefinition<Boolean> flag(String id, String name, boolean def,
            java.util.function.BooleanSupplier get, java.util.function.Consumer<Boolean> set) {
        return SettingDefinition.bool(id, name, describe(id), def, get::getAsBoolean, set);
    }

    private static List<SettingDefinition<?>> settingsOf(Feature feature, DropperUtilsConfig d) {
        List<SettingDefinition<?>> s = new ArrayList<>();
        if (feature == PerformanceOptimizerFeature.INSTANCE) {
            s.add(flag("adaptive_entity_distance", "Adaptive entity distance", d.adaptiveEntityDistance,
                    () -> DropperUtilsConfig.get().adaptiveEntityDistance,
                    value -> {
                        DropperUtilsConfig.get().adaptiveEntityDistance = value;
                        DropperUtilsConfig.save();
                        if (!value) AdaptiveEntityDistanceController.restore();
                    }));
            s.add(whole("minimum_entity_distance", "Minimum entity distance",
                    Math.round(d.minimumEntityDistanceRatio * 100.0f), 50, 100, "%",
                    () -> Math.round(DropperUtilsConfig.get().minimumEntityDistanceRatio * 100.0f),
                    value -> {
                        DropperUtilsConfig.get().minimumEntityDistanceRatio =
                                Math.max(0.5f, Math.min(1.0f, value / 100.0f));
                        DropperUtilsConfig.save();
                    }));
        }
        if (feature == NametagUtilsFeature.INSTANCE) {
            s.add(decimal("nameplate_scale", "Nameplate scale", d.nametagScale, 0.5, 2.0, "x",
                    NametagUtilsFeature::getScale, v -> NametagUtilsFeature.setScale((float) v)));
            s.add(flag("hide_player_nameplates", "Hide player nameplates", d.nametagHidePlayers,
                    NametagUtilsFeature::isHidePlayers, NametagUtilsFeature::setHidePlayers));
        }
        if (feature == ChatTimestampsFeature.INSTANCE) {
            List<String> formats = ChatTimestampsFeature.getFormats();
            s.add(SettingDefinition.choice("timestamp_format", "Timestamp format", describe("timestamp_format"), formats,
                    formats.get(0), ChatTimestampsFeature::getFormatLabel, ChatTimestampsFeature::setFormat));
        }
        if (feature == ChatToolsFeature.INSTANCE) {
            s.add(flag("merge_repeated_lines", "Merge repeated lines", d.chatCollapseDuplicates,
                    ChatToolsFeature::collapseDuplicates, ChatToolsFeature::setCollapseDuplicates));
            s.add(whole("chat_history", "Chat history", d.chatHistoryLines,
                    ChatToolsFeature.MIN_HISTORY, ChatToolsFeature.MAX_HISTORY, " lines",
                    ChatToolsFeature::getConfiguredHistoryLines, ChatToolsFeature::setHistoryLines));
        }
        if (feature == OgAnimationsFeature.INSTANCE) {
            s.add(SettingDefinition.choice("animation_profile", "Animation profile", describe("animation_profile"),
                    List.of("Classic 1.8.9", "Soft Legacy"), "Classic 1.8.9",
                    OgAnimationsFeature::getPresetLabel, OgAnimationsFeature::setPreset));
        }
        if (feature == FlyBoostFeature.INSTANCE) {
            s.add(decimal("flight_multiplier", "Singleplayer flight multiplier", d.flyBoostMultiplier,
                    1.0, 3.0, "x", FlyBoostFeature::getMultiplier, v -> FlyBoostFeature.setMultiplier((float) v)));
        }
        if (feature == ZoomFeature.INSTANCE) {
            s.add(whole("zoom_fov", "Zoom FOV", d.zoomFov, 1, 50, "", ZoomFeature::getZoomFov,
                    ZoomFeature::setZoomFov));
            s.add(decimal("zoom_speed", "Zoom Speed", d.zoomSpeed, 0.01, 0.5, "",
                    ZoomFeature::getConfiguredZoomSpeed, v -> ZoomFeature.setZoomSpeed((float) v)));
            s.add(decimal("scroll_strength", "Scroll Strength", d.zoomScrollStrength, 0.35, 0.90, "x",
                    ZoomFeature::getScrollStrength, v -> ZoomFeature.setScrollStrength((float) v)));
            s.add(flag("smooth_zoom", "Smooth Zoom", d.smoothZoom, ZoomFeature::isSmoothZoom,
                    ZoomFeature::setSmoothZoom));
        }
        if (feature == MotionBlurFeature.INSTANCE) {
            s.add(whole("shutter_length", "Blur amount", d.motionBlurAmount, 0, 100, "%",
                    MotionBlurFeature::getAmount, MotionBlurFeature::setAmount));
        }
        if (feature == LowFireFeature.INSTANCE) {
            s.add(whole("fire_height", "Fire Height", Math.round(100.0f - d.lowFireHeight * 100.0f), 0, 100, "%",
                    () -> Math.round(100.0f - DropperUtilsConfig.get().lowFireHeight * 100.0f),
                    value -> {
                        DropperUtilsConfig.get().lowFireHeight = 1.0f - value / 100.0f;
                        DropperUtilsConfig.save();
                    }));
            s.add(flag("hide_fire_overlay", "Hide Fire Overlay", d.lowFireHideOverlay,
                    LowFireFeature::isOverlayHidden, LowFireFeature::setOverlayHidden));
        }
        if (feature == GroundFireHeightFeature.INSTANCE) {
            s.add(whole("flame_height", "Flame Height", Math.round(d.groundFireHeight * 100.0f), 25, 200, "%",
                    () -> Math.round(GroundFireHeightFeature.getHeightScale() * 100.0f),
                    value -> GroundFireHeightFeature.setHeightScale(value / 100.0f)));
        }
        if (feature == FullbrightFeature.INSTANCE) {
            s.add(decimal("brightness", "Brightness", d.fullbrightBrightness, 0, 100, "%",
                    FullbrightFeature::getBrightness, v -> FullbrightFeature.setBrightness((float) v)));
            s.add(decimal("minimum_light", "Minimum Light", d.fullbrightMinimum, 0, 100, "%",
                    FullbrightFeature::getMinimumBrightness, v -> FullbrightFeature.setMinimumBrightness((float) v)));
        }
        if (feature == AnchorOptimizerFeature.INSTANCE) {
            s.add(whole("prediction_timeout", "Prediction Timeout", d.anchorPredictionTimeoutTicks, 5, 100,
                    " ticks", AnchorOptimizerFeature::getPredictionTimeout,
                    AnchorOptimizerFeature::setPredictionTimeout));
            s.add(decimal("prediction_range", "Prediction Range", d.anchorPredictionRange, 4, 16, " blocks",
                    AnchorOptimizerFeature::getPredictionRange, v -> AnchorOptimizerFeature.setPredictionRange((float) v)));
            s.add(flag("explosion_preview", "Explosion Preview", d.anchorExplosionPreview,
                    AnchorOptimizerFeature::isExplosionPreviewEnabled,
                    AnchorOptimizerFeature::setExplosionPreviewEnabled));
        }
        if (feature == NoExplosionEffectsFeature.INSTANCE) {
            s.add(flag("explosion_particles", "Explosion Particles", d.noExplosionParticles,
                    NoExplosionEffectsFeature::removeExplosionParticles,
                    NoExplosionEffectsFeature::setRemoveExplosionParticles));
            s.add(flag("explosion_smoke", "Explosion Smoke", d.noExplosionSmoke,
                    NoExplosionEffectsFeature::removeExplosionSmoke,
                    NoExplosionEffectsFeature::setRemoveExplosionSmoke));
        }
        if (feature == LowShieldFeature.INSTANCE) {
            s.add(whole("shield_drop", "Lower by", d.lowShieldAmount, 10, 100, "%",
                    () -> DropperUtilsConfig.get().lowShieldAmount,
                    value -> { DropperUtilsConfig.get().lowShieldAmount = value; DropperUtilsConfig.save(); }));
            s.add(whole("shield_side", "Move outward", d.lowShieldSide, 0, 100, "%",
                    () -> DropperUtilsConfig.get().lowShieldSide,
                    value -> { DropperUtilsConfig.get().lowShieldSide = value; DropperUtilsConfig.save(); }));
        }
        if (feature == name.vantaclient.client.feature.CustomSkyFeature.INSTANCE) {
            s.add(whole("sky_opacity", "Opacity", d.skyOpacity, 0, 100, "%",
                    () -> DropperUtilsConfig.get().skyOpacity,
                    value -> { DropperUtilsConfig.get().skyOpacity = value; DropperUtilsConfig.save(); }));
            s.add(whole("sky_horizon", "Horizon fade", d.skyHorizon, 0, 100, "%",
                    () -> DropperUtilsConfig.get().skyHorizon,
                    value -> { DropperUtilsConfig.get().skyHorizon = value; DropperUtilsConfig.save(); }));
            s.add(whole("sky_turn", "Turn", d.skyTurn, 0, 359, "",
                    () -> DropperUtilsConfig.get().skyTurn,
                    value -> { DropperUtilsConfig.get().skyTurn = value; DropperUtilsConfig.save(); }));
            s.add(whole("sky_spin", "Spin per minute", d.skySpin, 0, 90, "",
                    () -> DropperUtilsConfig.get().skySpin,
                    value -> { DropperUtilsConfig.get().skySpin = value; DropperUtilsConfig.save(); }));
            s.add(flag("sky_additive", "Add onto the game sky", d.skyAdditive,
                    () -> DropperUtilsConfig.get().skyAdditive,
                    value -> { DropperUtilsConfig.get().skyAdditive = value; DropperUtilsConfig.save(); }));
            s.add(flag("sky_show_sun", "Keep sun, moon and stars", d.skyShowSun,
                    () -> DropperUtilsConfig.get().skyShowSun,
                    value -> { DropperUtilsConfig.get().skyShowSun = value; DropperUtilsConfig.save(); }));
        }
        if (feature == ItemSizeFeature.INSTANCE) {
            s.add(whole("held_item_scale", "All items", d.itemScale, 10, 150, "%",
                    () -> DropperUtilsConfig.get().itemScale,
                    value -> { DropperUtilsConfig.get().itemScale = value; DropperUtilsConfig.save(); }));
            s.add(whole("held_item_height", "Item height", d.itemHeight, -50, 50, "%",
                    () -> DropperUtilsConfig.get().itemHeight,
                    value -> { DropperUtilsConfig.get().itemHeight = value; DropperUtilsConfig.save(); }));
            s.add(flag("item_size_uniform", "One size for every item", d.itemSizeUniform,
                    () -> DropperUtilsConfig.get().itemSizeUniform,
                    value -> { DropperUtilsConfig.get().itemSizeUniform = value; DropperUtilsConfig.save(); }));
        }
        if (feature == TotemPopFeature.INSTANCE) {
            s.add(whole("totem_animation_size", "Animation size", d.totemPopScale, 0, 100, "%",
                    () -> DropperUtilsConfig.get().totemPopScale,
                    value -> { DropperUtilsConfig.get().totemPopScale = value; DropperUtilsConfig.save(); }));
            s.add(flag("hide_totem_particles", "Hide totem particles", d.totemPopHideParticles,
                    () -> DropperUtilsConfig.get().totemPopHideParticles,
                    value -> { DropperUtilsConfig.get().totemPopHideParticles = value; DropperUtilsConfig.save(); }));
        }
        if (feature == HitColorFeature.INSTANCE) {
            s.add(SettingDefinition.choice("hit_tint", "Color", describe("hit_tint"), HitTint.NAMES,
                    d.hitColorName, () -> DropperUtilsConfig.get().hitColorName,
                    value -> { DropperUtilsConfig.get().hitColorName = value; DropperUtilsConfig.save(); }));
            s.add(whole("hit_tint_strength", "Strength", d.hitColorStrength, 0, 100, "%",
                    () -> DropperUtilsConfig.get().hitColorStrength,
                    value -> { DropperUtilsConfig.get().hitColorStrength = value; DropperUtilsConfig.save(); }));
        }
        if (feature == name.vantaclient.client.feature.BlockHighlightFeature.INSTANCE) {
            s.add(SettingDefinition.choice("block_color", "Color", describe("block_color"), name.vantaclient.client.util.Palette.NAMES,
                    d.blockHighlightColor, () -> DropperUtilsConfig.get().blockHighlightColor,
                    value -> { DropperUtilsConfig.get().blockHighlightColor = value; DropperUtilsConfig.save(); }));
            s.add(whole("block_width", "Thickness", d.blockHighlightWidth, 1, 8, "",
                    () -> DropperUtilsConfig.get().blockHighlightWidth,
                    value -> { DropperUtilsConfig.get().blockHighlightWidth = value; DropperUtilsConfig.save(); }));
            s.add(whole("block_fill", "Fill", d.blockHighlightFill, 0, 60, "%",
                    () -> DropperUtilsConfig.get().blockHighlightFill,
                    value -> { DropperUtilsConfig.get().blockHighlightFill = value; DropperUtilsConfig.save(); }));
        }
        if (feature == name.vantaclient.client.feature.HitboxFeature.INSTANCE) {
            s.add(SettingDefinition.choice("hitbox_color", "Color", describe("hitbox_color"), name.vantaclient.client.util.Palette.NAMES,
                    d.hitboxColor, () -> DropperUtilsConfig.get().hitboxColor,
                    value -> { DropperUtilsConfig.get().hitboxColor = value; DropperUtilsConfig.save(); }));
            s.add(whole("hitbox_width", "Thickness", d.hitboxWidth, 1, 6, "",
                    () -> DropperUtilsConfig.get().hitboxWidth,
                    value -> { DropperUtilsConfig.get().hitboxWidth = value; DropperUtilsConfig.save(); }));
            s.add(whole("hitbox_range", "Range", d.hitboxRange, 8, 96, " blocks",
                    () -> DropperUtilsConfig.get().hitboxRange,
                    value -> { DropperUtilsConfig.get().hitboxRange = value; DropperUtilsConfig.save(); }));
            s.add(flag("hitbox_players", "Players only", d.hitboxPlayersOnly,
                    () -> DropperUtilsConfig.get().hitboxPlayersOnly,
                    value -> { DropperUtilsConfig.get().hitboxPlayersOnly = value; DropperUtilsConfig.save(); }));
            s.add(flag("hitbox_look", "Look direction line", d.hitboxLookLine,
                    () -> DropperUtilsConfig.get().hitboxLookLine,
                    value -> { DropperUtilsConfig.get().hitboxLookLine = value; DropperUtilsConfig.save(); }));
        }
        if (feature == name.vantaclient.client.feature.DamageTintFeature.INSTANCE) {
            s.add(SettingDefinition.choice("damage_color", "Color", describe("damage_color"), name.vantaclient.client.util.Palette.NAMES,
                    d.damageTintColor, () -> DropperUtilsConfig.get().damageTintColor,
                    value -> { DropperUtilsConfig.get().damageTintColor = value; DropperUtilsConfig.save(); }));
            s.add(whole("damage_strength", "Strength", d.damageTintStrength, 5, 100, "%",
                    () -> DropperUtilsConfig.get().damageTintStrength,
                    value -> { DropperUtilsConfig.get().damageTintStrength = value; DropperUtilsConfig.save(); }));
        }
        if (feature == name.vantaclient.client.feature.NowPlayingFeature.INSTANCE) {
            s.add(flag("media_art", "Show artwork", d.nowPlayingArtwork,
                    () -> DropperUtilsConfig.get().nowPlayingArtwork,
                    value -> { DropperUtilsConfig.get().nowPlayingArtwork = value; DropperUtilsConfig.save(); }));
        }
        if (feature == name.vantaclient.client.feature.DurabilityWarningFeature.INSTANCE) {
            s.add(whole("durability_percent", "Warn below", d.durabilityWarningPercent, 1, 50, "%",
                    () -> DropperUtilsConfig.get().durabilityWarningPercent,
                    value -> { DropperUtilsConfig.get().durabilityWarningPercent = value; DropperUtilsConfig.save(); }));
        }
        if (feature == name.vantaclient.client.feature.WavyCapeFeature.INSTANCE) {
            s.add(whole("cape_strength", "Wave size", d.wavyCapeStrength, 10, 100, "%",
                    () -> DropperUtilsConfig.get().wavyCapeStrength,
                    value -> { DropperUtilsConfig.get().wavyCapeStrength = value; DropperUtilsConfig.save(); }));
            s.add(whole("cape_speed", "Wave speed", d.wavyCapeSpeed, 25, 200, "%",
                    () -> DropperUtilsConfig.get().wavyCapeSpeed,
                    value -> { DropperUtilsConfig.get().wavyCapeSpeed = value; DropperUtilsConfig.save(); }));
        }
        return s;
    }
}
