package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.util.ArrayList;
import java.util.List;

final class CubesWithoutBordersIntegration {
    private CubesWithoutBordersIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("cwb")) return null;
        try {
            Class<?> owner = Class.forName("dev.kirant.cwb.CWB");
            Object config = IntegrationReflection.staticField(owner, "CONFIG");
            Class<?> modeClass = Class.forName("dev.kirant.cwb.FullscreenMode");
            ModDescriptor.Builder descriptor = ModDescriptor.builder("cwb", "Cubes Without Borders")
                    .description("Borderless fullscreen mode, window behavior and platform-specific fullscreen settings.")
                    .version(IntegrationReflection.version("cwb"));

            addEnum(descriptor, config, modeClass, "getFullscreenMode", "setFullscreenMode",
                    "fullscreen_mode", "Fullscreen mode", "Fullscreen mode used when entering fullscreen.");
            addEnum(descriptor, config, modeClass, "getPreferredFullscreenMode", "setPreferredFullscreenMode",
                    "preferred_fullscreen_mode", "Preferred fullscreen mode", "Mode selected when toggling fullscreen with the fullscreen key.");

            addBoolean(descriptor, config, "getUseDelayedFullscreen", "setUseDelayedFullscreen",
                    "use_delayed_fullscreen", "Delayed fullscreen", "Wait until the game has loaded before switching to fullscreen.", true);
            addBoolean(descriptor, config, "getUseScaledFramebuffer", "setUseScaledFramebuffer",
                    "use_scaled_framebuffer", "Scaled framebuffer", "Use a full-resolution framebuffer on platforms with scaled screen coordinates.", true);
            addBoolean(descriptor, config, "getAutoHideDock", "setAutoHideDock",
                    "auto_hide_dock", "Auto-hide dock", "Automatically hide the macOS dock while in non-exclusive fullscreen.", false);
            addBoolean(descriptor, config, "getAutoHideMenuBar", "setAutoHideMenuBar",
                    "auto_hide_menu_bar", "Auto-hide menu bar", "Automatically hide the macOS menu bar while in non-exclusive fullscreen.", false);
            addBoolean(descriptor, config, "getPauseOnLostFocusDuringMultiplayer", "setPauseOnLostFocusDuringMultiplayer",
                    "pause_on_lost_focus_multiplayer", "Pause on lost focus in multiplayer",
                    "Apply the lost-focus pause behavior in multiplayer sessions.", true);

            addFullscreenType(descriptor, config, "getExclusiveFullscreenType", "setExclusiveFullscreenType",
                    "exclusive_fullscreen_type", "Exclusive fullscreen type");
            addFullscreenType(descriptor, config, "getBorderlessFullscreenType", "setBorderlessFullscreenType",
                    "borderless_fullscreen_type", "Borderless fullscreen type");
            addFullscreenType(descriptor, config, "getWindowedFullscreenType", "setWindowedFullscreenType",
                    "windowed_fullscreen_type", "Windowed fullscreen type");
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static void addEnum(ModDescriptor.Builder descriptor, Object config, Class<?> enumClass,
            String getter, String setter, String id, String name, String description)
            throws ReflectiveOperationException {
        List<String> choices = IntegrationReflection.enumNames(enumClass);
        Object defaultValue = IntegrationReflection.enumValue(enumClass,
                getter.equals("getPreferredFullscreenMode") ? "BORDERLESS" : "OFF");
        descriptor.setting(SettingDefinition.choice(id, name, description, choices,
                IntegrationReflection.enumName(defaultValue),
                () -> {
                    try { return IntegrationReflection.enumName(IntegrationReflection.invoke(config, getter)); }
                    catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                },
                selected -> {
                    try {
                        IntegrationReflection.invoke(config, setter, IntegrationReflection.enumValue(enumClass, selected));
                        IntegrationReflection.save(config);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Object config,
            String getter, String setter, String id, String name, String description, boolean defaultValue) {
        descriptor.setting(SettingDefinition.bool(id, name, description, defaultValue,
                () -> {
                    try { return (Boolean) IntegrationReflection.invoke(config, getter); }
                    catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    try {
                        IntegrationReflection.invoke(config, setter, value);
                        IntegrationReflection.save(config);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void addFullscreenType(ModDescriptor.Builder descriptor, Object config,
            String getter, String setter, String id, String name) throws ReflectiveOperationException {
        Class<?> typesClass = Class.forName("dev.kirant.cwb.FullscreenTypes");
        List<Object> typeValues = IntegrationReflection.arrayValues(
                IntegrationReflection.invokeStatic(typesClass, "values"));
        if (typeValues.isEmpty()) return;
        List<String> choices = new ArrayList<>();
        for (Object value : typeValues) {
            choices.add((String) IntegrationReflection.invoke(value, "id"));
        }
        Object current = IntegrationReflection.invoke(config, getter);
        String defaultValue = choices.contains(IntegrationReflection.invoke(current, "id").toString())
                ? IntegrationReflection.invoke(current, "id").toString() : choices.get(0);
        Class<?> typeClass = current.getClass();
        descriptor.setting(SettingDefinition.choice(id, name,
                "Platform-specific fullscreen window placement and window hints.", choices, defaultValue,
                () -> {
                    try { return (String) IntegrationReflection.invoke(IntegrationReflection.invoke(config, getter), "id"); }
                    catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                },
                selected -> {
                    try {
                        Object selectedType = typeValues.stream().filter(value -> {
                            try { return selected.equals(IntegrationReflection.invoke(value, "id")); }
                            catch (ReflectiveOperationException e) { return false; }
                        }).findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown fullscreen type: " + selected));
                        IntegrationReflection.invoke(config, setter, typeClass.cast(selectedType));
                        IntegrationReflection.save(config);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }
}
