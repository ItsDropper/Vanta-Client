package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/** Optional adapter for Zoomify's typed config entries and native JSON save routine. */
final class ZoomifyIntegration {
    private static final String SETTINGS_CLASS = "dev.isxander.zoomify.config.ZoomifySettings";

    private ZoomifyIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("zoomify")) return null;
        try {
            Class<?> settingsClass = Class.forName(SETTINGS_CLASS);
            Field companionField = settingsClass.getField("Companion");
            Object settings = companionField.get(null);
            if (settings == null) return null;

            ModDescriptor.Builder descriptor = ModDescriptor.builder("zoomify", "Zoomify")
                    .description("Zoom behavior, scrolling, spyglass and secondary zoom configuration.")
                    .version(FabricLoader.getInstance().getModContainer("zoomify")
                            .map(container -> container.getMetadata().getVersion().getFriendlyString())
                            .orElse(""));

            addInteger(descriptor, settings, "initialZoom", "Initial zoom", "Default zoom multiplier.", 1, 10);
            addDoubleBackedInteger(descriptor, settings, "scrollStepCount", "Scroll zoom steps",
                    "Maximum number of scroll zoom increments.", 3, 20);
            addScaledDouble(descriptor, settings, "zoomInTime", "Zoom-in duration",
                    "Time taken to reach the selected zoom level, in tenths of a second.", 1, 50);
            addScaledDouble(descriptor, settings, "zoomOutTime", "Zoom-out duration",
                    "Time taken to return to normal view, in tenths of a second.", 1, 50);
            addScaledDouble(descriptor, settings, "secondaryZoomInTime", "Secondary zoom-in duration",
                    "Time taken to reach the secondary zoom level, in tenths of a second.", 60, 300);
            addScaledDouble(descriptor, settings, "secondaryZoomOutTime", "Secondary zoom-out duration",
                    "Time taken to leave the secondary zoom level, in tenths of a second.", 0, 50);
            addInteger(descriptor, settings, "zoomPerStep", "Zoom per scroll step",
                    "Zoom multiplier percentage added per scroll step.", 110, 200);
            addInteger(descriptor, settings, "scrollZoomSmoothness", "Scroll zoom smoothness",
                    "Interpolation smoothness for scroll zoom.", 0, 100);
            addInteger(descriptor, settings, "relativeSensitivity", "Relative sensitivity",
                    "Mouse sensitivity percentage while zooming; zero disables the adjustment.", 0, 150);
            addInteger(descriptor, settings, "cinematicCamera", "Cinematic camera strength",
                    "Cinematic camera strength while zooming; zero disables it.", 0, 250);
            addInteger(descriptor, settings, "secondaryZoomAmount", "Secondary zoom amount",
                    "Multiplier used by the secondary zoom key.", 2, 10);

            addBoolean(descriptor, settings, "affectHandFov", "Affect hand FOV",
                    "Apply zoom to the first-person hand field of view.", true);
            addBoolean(descriptor, settings, "retainZoomSteps", "Retain zoom steps",
                    "Keep the selected scroll zoom level after releasing the zoom key.", false);
            addBoolean(descriptor, settings, "scrollZoom", "Scroll zoom",
                    "Enable zoom adjustment with the mouse wheel.", true);
            addBoolean(descriptor, settings, "relativeViewBobbing", "Relative view bobbing",
                    "Scale view bobbing relative to the zoom level.", true);
            addBoolean(descriptor, settings, "secondaryHideHUDOnZoom", "Hide HUD on secondary zoom",
                    "Hide the HUD while secondary zoom is active.", true);

            addEnum(descriptor, settings, "zoomKeyBehaviour", "Zoom key behavior",
                    "Choose whether the zoom key must be held or toggled.");
            addEnum(descriptor, settings, "zoomInTransition", "Zoom-in transition",
                    "Easing curve used when zooming in.");
            addEnum(descriptor, settings, "zoomOutTransition", "Zoom-out transition",
                    "Easing curve used when zooming out.");
            addEnum(descriptor, settings, "spyglassBehaviour", "Spyglass behavior",
                    "Choose how Zoomify interacts with the spyglass.");
            addEnum(descriptor, settings, "spyglassOverlayVisibility", "Spyglass overlay visibility",
                    "Choose when the spyglass overlay is displayed.");
            addEnum(descriptor, settings, "spyglassSoundBehaviour", "Spyglass sound behavior",
                    "Choose when spyglass zoom sounds are played.");

            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Object settings, String property,
            String name, String description, boolean defaultValue) throws ReflectiveOperationException {
        Object entry = entry(settings, property);
        if (!(readValue(entry) instanceof Boolean)) return;
        descriptor.setting(SettingDefinition.bool(property, name, description, defaultValue,
                () -> (Boolean) readValueUnchecked(entry),
                value -> writeValueAndSave(settings, entry, value)));
    }

    private static void addInteger(ModDescriptor.Builder descriptor, Object settings, String property,
            String name, String description, int minimum, int maximum) throws ReflectiveOperationException {
        Object entry = entry(settings, property);
        if (!(readValue(entry) instanceof Integer current)) return;
        Object defaultObject = entry.getClass().getMethod("defaultValue").invoke(entry);
        if (!(defaultObject instanceof Integer defaultValue)
                || defaultValue < minimum || defaultValue > maximum) return;
        descriptor.setting(SettingDefinition.integer(property, name, description,
                defaultValue, minimum, maximum,
                () -> ((Number) readValueUnchecked(entry)).intValue(),
                value -> writeValueAndSave(settings, entry, value)));
    }

    private static void addScaledDouble(ModDescriptor.Builder descriptor, Object settings,
            String property, String name, String description, int minimum, int maximum)
            throws ReflectiveOperationException {
        Object entry = entry(settings, property);
        if (!(readValue(entry) instanceof Double)) return;
        Object defaultObject = entry.getClass().getMethod("defaultValue").invoke(entry);
        if (!(defaultObject instanceof Double defaultValue)) return;
        int scaledDefault = (int) Math.round(defaultValue * 10.0);
        if (scaledDefault < minimum || scaledDefault > maximum) return;
        descriptor.setting(SettingDefinition.integer(property, name, description,
                scaledDefault, minimum, maximum,
                () -> (int) Math.round(((Number) readValueUnchecked(entry)).doubleValue() * 10.0),
                value -> writeValueAndSave(settings, entry, value / 10.0)).unit(" tenths of a second"));
    }

    private static void addDoubleBackedInteger(ModDescriptor.Builder descriptor, Object settings,
            String property, String name, String description, int minimum, int maximum)
            throws ReflectiveOperationException {
        addInteger(descriptor, settings, property, name, description, minimum, maximum);
    }

    private static void addEnum(ModDescriptor.Builder descriptor, Object settings, String property,
            String name, String description) throws ReflectiveOperationException {
        Object entry = entry(settings, property);
        Object current = readValue(entry);
        if (!(current instanceof Enum<?> value)) return;
        List<String> choices = Arrays.stream(value.getDeclaringClass().getEnumConstants())
                .map(constant -> ((Enum<?>) constant).name()).toList();
        Object defaultObject = entry.getClass().getMethod("defaultValue").invoke(entry);
        if (!(defaultObject instanceof Enum<?> defaultValue)
                || choices.isEmpty() || !choices.contains(defaultValue.name())) return;
        descriptor.setting(SettingDefinition.choice(property, name, description, choices, defaultValue.name(),
                () -> ((Enum<?>) readValueUnchecked(entry)).name(),
                selected -> {
                    @SuppressWarnings({"rawtypes", "unchecked"})
                    Object enumValue = Enum.valueOf((Class) value.getDeclaringClass(), selected);
                    writeValueAndSave(settings, entry, enumValue);
                }));
    }

    private static Object entry(Object settings, String property) throws ReflectiveOperationException {
        String getter = "get" + Character.toUpperCase(property.charAt(0)) + property.substring(1);
        return settings.getClass().getMethod(getter).invoke(settings);
    }

    private static Object readValue(Object entry) throws ReflectiveOperationException {
        return entry.getClass().getMethod("get").invoke(entry);
    }

    private static Object readValueUnchecked(Object entry) {
        try { return readValue(entry); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static void writeValueAndSave(Object settings, Object entry, Object value) {
        try {
            Method setter = Arrays.stream(entry.getClass().getMethods())
                    .filter(method -> method.getName().equals("set") && method.getParameterCount() == 1
                            && (value == null || method.getParameterTypes()[0].isAssignableFrom(value.getClass())))
                    .findFirst().orElseThrow(() -> new NoSuchMethodException("ConfigEntry.set"));
            setter.invoke(entry, value);
            settings.getClass().getMethod("saveToFile").invoke(settings);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not save Zoomify setting", e);
        }
    }
}
