package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.util.List;

final class VoxyIntegration {
    private VoxyIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("voxy")) return null;
        try {
            Class<?> owner = Class.forName("me.cortex.voxy.client.config.VoxyConfig");
            Object config = IntegrationReflection.staticField(owner, "CONFIG");
            ModDescriptor.Builder descriptor = ModDescriptor.builder("voxy", "Voxy")
                    .description("Voxy LOD rendering, ingestion, threading and renderer quality settings.")
                    .version(IntegrationReflection.version("voxy"));

            addBoolean(descriptor, config, "enabled", "Enabled", "Enable Voxy.", true);
            addBoolean(descriptor, config, "enableRendering", "Enable rendering", "Enable Voxy's LOD renderer.", true);
            addBoolean(descriptor, config, "ingestEnabled", "Enable chunk ingestion", "Allow Voxy to ingest world chunks.", true);
            addDecimal(descriptor, config, "sectionRenderDistance", "Section render distance",
                    "Voxy LOD section render distance.", 16.0, 0.625, 64.0, " chunks");
            Class<?> cpuLayout = Class.forName("me.cortex.voxy.common.util.cpu.CpuLayout");
            int coreCount = ((Number) IntegrationReflection.invokeStatic(cpuLayout, "getCoreCount")).intValue();
            addInteger(descriptor, config, "serviceThreads", "Service threads",
                    "Number of worker threads used by Voxy.", Math.max(1, (int) (coreCount / 1.5)),
                    1, Math.max(1, coreCount));
            addDecimal(descriptor, config, "subDivisionSize", "Subdivision size",
                    "World-space subdivision size used by the LOD renderer.", 64.0, 28.0, 256.0, "");
            addBoolean(descriptor, config, "dontUseSodiumBuilderThreads", "Use dedicated Voxy builder threads",
                    "Do not reuse Sodium's chunk builder threads.", false);
            addEnum(descriptor, config, "getFogMode", "setFogMode", "fog_mode", "Environmental fog",
                    "Select the environmental fog mode.", "FOG_AND_FADE");
            addEnum(descriptor, config, "getSSAOMode", "setSSAOMode", "ssao_mode", "SSAO mode",
                    "Select Voxy's ambient occlusion mode.", "AUTO");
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
                defaultValue,
                () -> {
                    try { return field.getBoolean(config); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    try {
                        field.setBoolean(config, value);
                        IntegrationReflection.save(config);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void addInteger(ModDescriptor.Builder descriptor, Object config,
            String fieldName, String name, String description, int defaultValue, int minimum, int maximum)
            throws ReflectiveOperationException {
        Field field = config.getClass().getField(fieldName);
        descriptor.setting(SettingDefinition.integer(IntegrationReflection.snake(fieldName), name, description,
                defaultValue, minimum, maximum,
                () -> {
                    try { return field.getInt(config); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    try {
                        field.setInt(config, value);
                        IntegrationReflection.save(config);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void addDecimal(ModDescriptor.Builder descriptor, Object config,
            String fieldName, String name, String description, double defaultValue,
            double minimum, double maximum, String unit) throws ReflectiveOperationException {
        Field field = config.getClass().getField(fieldName);
        descriptor.setting(SettingDefinition.decimal(IntegrationReflection.snake(fieldName), name, description,
                defaultValue, minimum, maximum,
                () -> {
                    try { return ((Number) field.get(config)).doubleValue(); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    try {
                        field.setFloat(config, value.floatValue());
                        IntegrationReflection.save(config);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }).unit(unit));
    }

    private static void addEnum(ModDescriptor.Builder descriptor, Object config,
            String getter, String setter, String id, String name, String description, String defaultValue)
            throws ReflectiveOperationException {
        Object current = IntegrationReflection.invoke(config, getter);
        Class<?> enumClass = current.getClass();
        List<String> choices = IntegrationReflection.enumNames(enumClass);
        descriptor.setting(SettingDefinition.choice(id, name, description, choices, defaultValue,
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
}
