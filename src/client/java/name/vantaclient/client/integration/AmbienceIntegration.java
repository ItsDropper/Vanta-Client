package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Optional adapter for Ambience's WalksyLib-backed configuration. */
final class AmbienceIntegration {
    private static final String CONFIG_CLASS = "walksy.ambience.config.Config";
    private static final List<String> BOOLEAN_SETTINGS = List.of(
            "modEnabled", "overrideTime", "skyColorEnabled",
            "overWorldFogColorEnabled", "netherFogColorEnabled", "endFogColorEnabled",
            "fogDistanceEnabled", "waterColorEnabled", "lavaTintEnabled", "cloudColorEnabled",
            "grassBlockColorEnabled", "grassColorEnabled", "fernColorEnabled",
            "vineColorEnabled", "lilyPadColorEnabled", "seagrassColorEnabled", "leafColorEnabled"
    );
    private static final List<String> COLOR_SETTINGS = List.of(
            "skyColor", "overworldFogColor", "netherFogColor", "endFogColor",
            "waterColor", "lavaTint", "cloudColor", "grassBlockColor", "grassColor",
            "fernColor", "vineColor", "lilyPadColor", "seagrassColor", "leafColor"
    );

    private AmbienceIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("ambience")) return null;
        try {
            Class<?> configClass = Class.forName(CONFIG_CLASS);
            Object configDefinition = configClass.getDeclaredConstructor().newInstance();
            Object nativeConfig = configClass.getMethod("getOrCreateConfig").invoke(configDefinition);
            if (nativeConfig == null) return null;

            ModDescriptor.Builder descriptor = ModDescriptor.builder("ambience", "Ambience")
                    .description("Environment color, atmosphere, fog, fluid, foliage and time settings.")
                    .version(FabricLoader.getInstance().getModContainer("ambience")
                            .map(container -> container.getMetadata().getVersion().getFriendlyString())
                            .orElse(""));

            for (String name : BOOLEAN_SETTINGS) addBoolean(descriptor, configClass, nativeConfig, name);
            addInteger(descriptor, configClass, nativeConfig, "overridedTime",
                    "Time value", "World time override, from 0 to 24000.", 0, 24000);
            addDecimal(descriptor, configClass, nativeConfig, "fogDistance",
                    "Fog distance", "Overworld fog distance in chunks.", 0.0, 33.0);
            for (String name : COLOR_SETTINGS) addColor(descriptor, configClass, nativeConfig, name);
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // The optional WalksyLib dependency or config registry may not be ready yet.
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Class<?> owner,
            Object nativeConfig, String name) throws ReflectiveOperationException {
        Field field = owner.getField(name);
        if (field.getType() != boolean.class) return;
        String id = camelToSnake(name);
        descriptor.setting(SettingDefinition.bool(id, humanize(name),
                "Ambience configuration: " + humanize(name) + ".", field.getBoolean(null),
                () -> readBoolean(field),
                value -> {
                    write(field, value);
                    save(nativeConfig);
                }));
    }

    private static void addInteger(ModDescriptor.Builder descriptor, Class<?> owner,
            Object nativeConfig, String name, String label, String description, int minimum, int maximum)
            throws ReflectiveOperationException {
        Field field = owner.getField(name);
        if (field.getType() != int.class) return;
        int defaultValue = field.getInt(null);
        if (defaultValue < minimum || defaultValue > maximum) return;
        descriptor.setting(SettingDefinition.integer(camelToSnake(name), label, description,
                defaultValue, minimum, maximum,
                () -> ((Number) read(field)).intValue(),
                value -> {
                    write(field, value);
                    save(nativeConfig);
                }));
    }

    private static void addDecimal(ModDescriptor.Builder descriptor, Class<?> owner,
            Object nativeConfig, String name, String label, String description, double minimum, double maximum)
            throws ReflectiveOperationException {
        Field field = owner.getField(name);
        if (field.getType() != double.class) return;
        double defaultValue = field.getDouble(null);
        if (defaultValue < minimum || defaultValue > maximum) return;
        descriptor.setting(SettingDefinition.decimal(camelToSnake(name), label, description,
                defaultValue, minimum, maximum,
                () -> ((Number) read(field)).doubleValue(),
                value -> {
                    write(field, value);
                    save(nativeConfig);
                }));
    }

    private static void addColor(ModDescriptor.Builder descriptor, Class<?> owner,
            Object nativeConfig, String name) throws ReflectiveOperationException {
        Field field = owner.getField(name);
        Object color = field.get(null);
        if (color == null) return;
        Class<?> colorClass = field.getType();
        Method red = colorClass.getMethod("getRed");
        Method green = colorClass.getMethod("getGreen");
        Method blue = colorClass.getMethod("getBlue");
        Constructor<?> constructor = colorClass.getConstructor(int.class, int.class, int.class);
        String defaultValue = colorHex(color, red, green, blue);
        String id = camelToSnake(name);
        descriptor.setting(SettingDefinition.string(id, humanize(name), "Hex color used by Ambience.",
                defaultValue, 7,
                () -> colorHexUnchecked(field, red, green, blue),
                value -> {
                    if (!value.matches("#[0-9a-fA-F]{6}"))
                        throw new IllegalArgumentException("Color must use #RRGGBB format");
                    try {
                        int rgb = Integer.parseInt(value.substring(1), 16);
                        Object current = read(field);
                        int alpha = ((Number) colorClass.getMethod("getAlpha").invoke(current)).intValue();
                        Object replacement = constructor.getParameterCount() == 4
                                ? constructor.newInstance((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, alpha)
                                : constructor.newInstance((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255);
                        replacement.getClass().getMethod("setRainbow", boolean.class)
                                .invoke(replacement, current.getClass().getMethod("isRainbow").invoke(current));
                        replacement.getClass().getMethod("setRainbowSpeed", int.class)
                                .invoke(replacement, current.getClass().getMethod("getRainbowSpeed").invoke(current));
                        replacement.getClass().getMethod("setPulse", boolean.class)
                                .invoke(replacement, current.getClass().getMethod("isPulse").invoke(current));
                        replacement.getClass().getMethod("setPulseSpeed", int.class)
                                .invoke(replacement, current.getClass().getMethod("getPulseSpeed").invoke(current));
                        write(field, replacement);
                        save(nativeConfig);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException("Could not update Ambience color " + name, e);
                    }
                }));
    }

    private static String colorHexUnchecked(Field field, Method red, Method green, Method blue) {
        try { return colorHex(read(field), red, green, blue); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static String colorHex(Object color, Method red, Method green, Method blue)
            throws ReflectiveOperationException {
        return "#%02X%02X%02X".formatted(
                ((Number) red.invoke(color)).intValue(),
                ((Number) green.invoke(color)).intValue(),
                ((Number) blue.invoke(color)).intValue());
    }

    private static boolean readBoolean(Field field) {
        try { return field.getBoolean(null); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    private static Object read(Field field) {
        try { return field.get(null); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    private static void write(Field field, Object value) {
        try { field.set(null, value); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    private static void save(Object nativeConfig) {
        try {
            nativeConfig.getClass().getMethod("save").invoke(nativeConfig);
            nativeConfig.getClass().getMethod("runSave").invoke(nativeConfig);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not save Ambience configuration", e);
        }
    }

    private static String camelToSnake(String value) {
        return value.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
    }

    private static String humanize(String value) {
        return camelToSnake(value).replace('_', ' ');
    }
}
