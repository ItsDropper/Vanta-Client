package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.util.List;

final class NvidiumIntegration {
    private NvidiumIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("nvidium")) return null;
        try {
            Class<?> owner = Class.forName("me.cortex.nvidium.Nvidium");
            Object config = IntegrationReflection.staticField(owner, "config");
            ModDescriptor.Builder descriptor = ModDescriptor.builder("nvidium", "Nvidium")
                    .description("Nvidium renderer configuration. Some options require a renderer reload or game restart.")
                    .version(IntegrationReflection.version("nvidium"));

            addInteger(descriptor, config, "region_keep_distance", "Region keep distance",
                    "How far Nvidium keeps region data available.", 32, 32, 256, " chunks");
            addBoolean(descriptor, config, "enable_temporal_coherence", "Temporal coherence",
                    "Enable temporal coherence in the Nvidium renderer.", true);
            addBoolean(descriptor, config, "async_bfs", "Asynchronous breadth-first search",
                    "Run the visibility traversal asynchronously. Requires a renderer reload.", true);
            addBoolean(descriptor, config, "automatic_memory", "Automatic GPU memory limit",
                    "Let Nvidium determine the geometry memory budget automatically.", true);
            addInteger(descriptor, config, "max_geometry_memory", "Maximum geometry memory",
                    "GPU geometry memory budget when automatic memory is disabled.", 2048, 2048, 32768, " MB")
                    .visibleWhen(() -> !readBoolean(config, "automatic_memory"));
            addBoolean(descriptor, config, "render_fog", "Render fog",
                    "Render vanilla fog through Nvidium. Requires a renderer reload.", true);
            addEnum(descriptor, config, "translucency_sorting_level", "Translucency sorting",
                    "How Nvidium sorts translucent terrain. Requires a renderer reload.", "QUADS");
            addEnum(descriptor, config, "statistics_level", "Statistics logging",
                    "Choose the detail level for Nvidium renderer statistics.", "NONE");
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Object config,
            String fieldName, String name, String description, boolean defaultValue)
            throws ReflectiveOperationException {
        Field field = config.getClass().getField(fieldName);
        descriptor.setting(SettingDefinition.bool(IntegrationReflection.snake(fieldName), name, description,
                defaultValue, () -> readBoolean(config, fieldName),
                value -> {
                    try {
                        field.setBoolean(config, value);
                        IntegrationReflection.save(config);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static SettingDefinition<Integer> addInteger(ModDescriptor.Builder descriptor, Object config,
            String fieldName, String name, String description, int defaultValue, int minimum, int maximum, String unit)
            throws ReflectiveOperationException {
        Field field = config.getClass().getField(fieldName);
        SettingDefinition<Integer> setting = SettingDefinition.integer(IntegrationReflection.snake(fieldName),
                name, description, defaultValue, minimum, maximum,
                () -> {
                    try { return field.getInt(config); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    try {
                        field.setInt(config, fieldName.equals("max_geometry_memory") ? Math.round(value / 512.0f) * 512 : value);
                        IntegrationReflection.save(config);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                });
        descriptor.setting(setting.unit(unit));
        return setting;
    }

    private static void addEnum(ModDescriptor.Builder descriptor, Object config,
            String fieldName, String name, String description, String defaultValue)
            throws ReflectiveOperationException {
        Field field = config.getClass().getField(fieldName);
        Class<?> enumClass = field.getType();
        List<String> choices = IntegrationReflection.enumNames(enumClass);
        descriptor.setting(SettingDefinition.choice(IntegrationReflection.snake(fieldName), name,
                description, choices, defaultValue,
                () -> {
                    try { return IntegrationReflection.enumName(field.get(config)); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                selected -> {
                    try {
                        field.set(config, IntegrationReflection.enumValue(enumClass, selected));
                        IntegrationReflection.save(config);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static boolean readBoolean(Object config, String fieldName) {
        try { return config.getClass().getField(fieldName).getBoolean(config); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
}
