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

            discoverSettings(descriptor, configClass, nativeConfig);
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // The optional WalksyLib dependency or config registry may not be ready yet.
            return null;
        }
    }

    /**
     * Ambience V2 has changed its Config field names between releases. Discover the public
     * static configuration values from the loaded version instead of assuming an old schema.
     */
    private static void discoverSettings(ModDescriptor.Builder descriptor, Class<?> owner,
            Object nativeConfig) throws ReflectiveOperationException {
        for (Field field : owner.getFields()) {
            int modifiers = field.getModifiers();
            if (!java.lang.reflect.Modifier.isStatic(modifiers)
                    || java.lang.reflect.Modifier.isFinal(modifiers)
                    || field.isSynthetic()) continue;
            Class<?> type = field.getType();
            String name = field.getName();
            if (type == boolean.class) {
                addBoolean(descriptor, owner, nativeConfig, name);
                continue;
            }
            String normalized = name.toLowerCase(java.util.Locale.ROOT);
            if (type == int.class && normalized.contains("time")) {
                addInteger(descriptor, owner, nativeConfig, name, humanize(name),
                        "World time override.", 0, 24000);
            } else if ((type == double.class || type == float.class)
                    && normalized.contains("distance")) {
                addDecimal(descriptor, owner, nativeConfig, name, humanize(name),
                        "Fog distance.", 0.0, 33.0);
            } else if (isColorField(field)) {
                addColor(descriptor, owner, nativeConfig, name);
            }
        }
    }

    private static boolean isColorField(Field field) {
        try {
            Class<?> type = field.getType();
            type.getMethod("getRed");
            type.getMethod("getGreen");
            type.getMethod("getBlue");
            type.getMethod("getAlpha");
            type.getConstructor(int.class, int.class, int.class, int.class);
            return field.get(null) != null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Class<?> owner,
            Object nativeConfig, String name) throws ReflectiveOperationException {
        Field field = owner.getField(name);
        if (field.getType() != boolean.class) return;
        String id = camelToSnake(name);
        boolean defaultValue = field.getBoolean(null);
        descriptor.setting(SettingDefinition.bool(id, humanize(name),
                "Ambience configuration: " + humanize(name) + ".", defaultValue,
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
        if (field.getType() != double.class && field.getType() != float.class) return;
        double defaultValue = field.getType() == float.class ? field.getFloat(null) : field.getDouble(null);
        if (defaultValue < minimum || defaultValue > maximum) return;
        descriptor.setting(SettingDefinition.decimal(camelToSnake(name), label, description,
                defaultValue, minimum, maximum,
                () -> ((Number) read(field)).doubleValue(),
                value -> {
                    Object storedValue = field.getType() == float.class
                            ? Float.valueOf(value.floatValue()) : Double.valueOf(value);
                    write(field, storedValue);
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
        Constructor<?> constructor = colorClass.getConstructor(int.class, int.class, int.class, int.class);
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
                        Object replacement = constructor.newInstance((rgb >> 16) & 255,
                                (rgb >> 8) & 255, rgb & 255, alpha);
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
