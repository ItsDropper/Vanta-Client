package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/** Optional adapter for BetterHurtCam's UkuLib config manager. */
final class BetterHurtCamIntegration {
    private BetterHurtCamIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("betterhurtcam")) return null;
        try {
            Class<?> owner = Class.forName("net.uku3lig.betterhurtcam.BetterHurtCam");
            Object manager = owner.getMethod("getManager").invoke(null);
            Object config = manager.getClass().getMethod("getConfig").invoke(manager);
            if (manager == null || config == null) return null;

            ModDescriptor.Builder descriptor = ModDescriptor.builder("betterhurtcam", "BetterHurtCam")
                    .description("Damage camera strength, behavior and visual effect settings.")
                    .version(FabricLoader.getInstance().getModContainer("betterhurtcam")
                            .map(container -> container.getMetadata().getVersion().getFriendlyString())
                            .orElse(""));

            addBoolean(descriptor, manager, config, "enabled", "Enabled",
                    "Enable or disable the hurt camera effect.", true);
            addBoolean(descriptor, manager, config, "heartBlink", "Heart blink",
                    "Enable the low-health heart blinking effect.", true);
            addMultiplier(descriptor, manager, config);
            addType(descriptor, manager, config);
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Object manager, Object config,
            String property, String name, String description, boolean defaultValue)
            throws ReflectiveOperationException {
        Method getter = config.getClass().getMethod("is" + property.substring(0, 1).toUpperCase() + property.substring(1));
        Method setter = config.getClass().getMethod("set" + property.substring(0, 1).toUpperCase() + property.substring(1), boolean.class);
        descriptor.setting(SettingDefinition.bool(property.toLowerCase(java.util.Locale.ROOT), name,
                description, defaultValue,
                () -> (Boolean) invokeUnchecked(getter, config),
                value -> {
                    invokeUnchecked(setter, config, value);
                    save(manager);
                }));
    }

    private static void addMultiplier(ModDescriptor.Builder descriptor, Object manager, Object config)
            throws ReflectiveOperationException {
        Method getter = config.getClass().getMethod("getMultiplier");
        Method setter = config.getClass().getMethod("setMultiplier", double.class);
        double current = ((Number) getter.invoke(config)).doubleValue();
        if (!Double.isFinite(current)) return;
        double bound = Math.max(1000.0, Math.abs(current) * 2.0 + 1.0);
        descriptor.setting(SettingDefinition.decimal("multiplier", "Hurt camera strength",
                "Multiplier applied to the hurt camera effect.", current, -bound, bound,
                () -> ((Number) invokeUnchecked(getter, config)).doubleValue(),
                value -> {
                    invokeUnchecked(setter, config, value);
                    save(manager);
                }));
    }

    private static void addType(ModDescriptor.Builder descriptor, Object manager, Object config)
            throws ReflectiveOperationException {
        Method getter = config.getClass().getMethod("getType");
        Method setter = config.getClass().getMethod("setType", getter.getReturnType());
        Object current = getter.invoke(config);
        if (!(current instanceof Enum<?> value)) return;
        List<String> choices = Arrays.stream(value.getDeclaringClass().getEnumConstants())
                .map(item -> ((Enum<?>) item).name()).toList();
        String defaultValue = choices.contains("YAW_BASED") ? "YAW_BASED" : value.name();
        descriptor.setting(SettingDefinition.choice("hurtcam_type", "Hurt camera type",
                "Choose the direction behavior used by the hurt camera.", choices, defaultValue,
                () -> ((Enum<?>) invokeUnchecked(getter, config)).name(),
                selected -> {
                    try {
                        @SuppressWarnings({"rawtypes", "unchecked"})
                        Object enumValue = Enum.valueOf((Class) value.getDeclaringClass(), selected);
                        invokeUnchecked(setter, config, enumValue);
                        save(manager);
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("Unknown hurt camera type: " + selected, e);
                    }
                }));
    }

    private static Object invokeUnchecked(Method method, Object target, Object... args) {
        try { return method.invoke(target, args); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static void save(Object manager) {
        try { manager.getClass().getMethod("saveConfig").invoke(manager); }
        catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not save BetterHurtCam configuration", e);
        }
    }
}
