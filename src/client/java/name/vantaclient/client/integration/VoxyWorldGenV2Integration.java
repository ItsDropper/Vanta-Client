package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;

final class VoxyWorldGenV2Integration {
    private VoxyWorldGenV2Integration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("voxyworldgenv2")) return null;
        try {
            Class<?> owner = Class.forName("com.ethan.voxyworldgenv2.core.Config");
            Object config = IntegrationReflection.staticField(owner, "DATA");
            ModDescriptor.Builder descriptor = ModDescriptor.builder("voxyworldgenv2", "Voxy World Gen V2")
                    .description("Background chunk generation radius, scheduling and queue settings for Voxy LOD data.")
                    .version(IntegrationReflection.version("voxyworldgenv2"));

            addBoolean(descriptor, owner, config, "enabled", "Enabled",
                    "Enable background chunk generation.", true);
            addBoolean(descriptor, owner, config, "showF3MenuStats", "Show F3 statistics",
                    "Display Voxy World Gen V2 statistics in the debug screen.", true);
            addInteger(descriptor, owner, config, "generationRadius", "Generation radius",
                    "Maximum radius around players for background chunk generation.", 128, 1, 512);
            addInteger(descriptor, owner, config, "update_interval", "Update interval",
                    "Legacy update interval used by compatibility code.", 20, 1, 200);
            addInteger(descriptor, owner, config, "maxQueueSize", "Maximum queue size",
                    "Maximum number of pending chunk generation tasks.", 20000, 1, 1000000);
            addInteger(descriptor, owner, config, "maxActiveTasks", "Maximum active tasks",
                    "Maximum number of chunk generation tasks running concurrently.", 20, 1, 128);
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Class<?> owner, Object config,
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
                        saveAndReload(owner);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void addInteger(ModDescriptor.Builder descriptor, Class<?> owner, Object config,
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
                        saveAndReload(owner);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void saveAndReload(Class<?> owner) {
        try {
            IntegrationReflection.invokeStatic(owner, "save");
            Class<?> manager = Class.forName("com.ethan.voxyworldgenv2.core.ChunkGenerationManager");
            Object instance = IntegrationReflection.invokeStatic(manager, "getInstance");
            IntegrationReflection.invoke(instance, "scheduleConfigReload");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not apply Voxy World Gen V2 configuration", e);
        }
    }
}
