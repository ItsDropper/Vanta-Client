package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.util.List;

final class CommandKeysIntegration {
    private CommandKeysIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("commandkeys")) return null;
        try {
            Class<?> configClass = Class.forName("dev.terminalmc.commandkeys.config.Config");
            Class<?> macroClass = Class.forName("dev.terminalmc.commandkeys.config.Macro");
            Object config = IntegrationReflection.invokeStatic(configClass, "getAndSave");
            ModDescriptor.Builder descriptor = ModDescriptor.builder("commandkeys", "CommandKeys")
                    .description("Global macro defaults and command rate-limiting settings. Individual profiles and macros remain managed by CommandKeys.")
                    .version(IntegrationReflection.version("commandkeys"));

            addInteger(descriptor, configClass, config, "ratelimitCount", "Rate limit count",
                    "Maximum number of macro messages allowed in the rate-limit window.", 4, 1, 20);
            addInteger(descriptor, configClass, config, "ratelimitTicks", "Rate limit window",
                    "Length of the macro rate-limit window in ticks.", 20, 1, 200);
            addBoolean(descriptor, configClass, config, "ratelimitStrict", "Strict rate limiting",
                    "Apply strict rate limiting to macro messages.", false);
            addBoolean(descriptor, configClass, config, "ratelimitSp", "Rate limit singleplayer",
                    "Apply rate limiting in singleplayer worlds.", false);
            addInteger(descriptor, configClass, config, "lengthLimitLength", "Message length limit",
                    "Maximum message length accepted by CommandKeys.", 256, 1, 256);

            addEnumField(descriptor, configClass, macroClass, config,
                    "defaultConflictStrategy", "Default conflict strategy",
                    "Default handling when a macro key conflicts with a Minecraft keybind.",
                    "conflictStrategyDefault");
            addEnumField(descriptor, configClass, macroClass, config,
                    "defaultSendMode", "Default send mode",
                    "Default action mode for newly created macros.", "sendModeDefault");
            addEnumField(descriptor, configClass, macroClass, config,
                    "defaultActivationType", "Default activation type",
                    "Default activation behavior for newly created macros.", "activationTypeDefault");
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static void addInteger(ModDescriptor.Builder descriptor, Class<?> owner, Object config,
            String property, String name, String description, int defaultValue, int minimum, int maximum)
            throws ReflectiveOperationException {
        String suffix = Character.toUpperCase(property.charAt(0)) + property.substring(1);
        descriptor.setting(SettingDefinition.integer(IntegrationReflection.snake(property), name, description,
                defaultValue, minimum, maximum,
                () -> {
                    try { return ((Number) IntegrationReflection.invoke(config, "get" + suffix)).intValue(); }
                    catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    try {
                        IntegrationReflection.invoke(config, "set" + suffix, value);
                        IntegrationReflection.saveStatic(owner, "save");
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Class<?> owner, Object config,
            String property, String name, String description, boolean defaultValue)
            throws ReflectiveOperationException {
        Field field = owner.getField(property);
        descriptor.setting(SettingDefinition.bool(IntegrationReflection.snake(property), name, description,
                defaultValue,
                () -> {
                    try { return field.getBoolean(config); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    try {
                        field.setBoolean(config, value);
                        IntegrationReflection.saveStatic(owner, "save");
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void addEnumField(ModDescriptor.Builder descriptor, Class<?> configClass,
            Class<?> macroClass, Object config, String property, String name, String description,
            String defaultField) throws ReflectiveOperationException {
        Field field = configClass.getField(property);
        Object defaultValue = macroClass.getField(defaultField).get(null);
        List<String> choices = IntegrationReflection.enumNames(field.getType());
        descriptor.setting(SettingDefinition.choice(IntegrationReflection.snake(property), name, description,
                choices, IntegrationReflection.enumName(defaultValue),
                () -> {
                    try { return IntegrationReflection.enumName(field.get(config)); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                selected -> {
                    try {
                        field.set(config, IntegrationReflection.enumValue(field.getType(), selected));
                        IntegrationReflection.saveStatic(configClass, "save");
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }
}
