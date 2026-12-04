package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

final class TotemTweaksIntegration {
    private TotemTweaksIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("totemtweaks")) return null;
        try {
            Class<?> owner = Class.forName("net.pathdos.totemtweaks.TotemTweaks");
            Object settings = IntegrationReflection.invokeStatic(owner, "settings");
            ModDescriptor.Builder descriptor = ModDescriptor.builder("totemtweaks", "Totem Tweaks")
                    .description("Totem size, pop animation, rotation and size animation settings.")
                    .version(IntegrationReflection.version("totemtweaks"));

            addDecimal(descriptor, owner, settings, "totemSize", "Totem size", "Size of the held totem.", 1.0, 0.05, 2.0);
            addDecimal(descriptor, owner, settings, "popSize", "Pop size", "Scale of the totem pop animation.", 0.3, 0.05, 2.0);
            addBoolean(descriptor, owner, settings, "disableEquipAnimation", "Disable equip animation",
                    "Disable the totem equip animation.", false);
            addBoolean(descriptor, owner, settings, "popAnimation", "Pop animation",
                    "Enable the totem pop animation.", true);
            addInteger(descriptor, owner, settings, "animationSpeed", "Animation speed",
                    "Totem pop animation duration in ticks.", 40, 1, 100);
            addBoolean(descriptor, owner, settings, "lockRotationPosition", "Lock rotation position",
                    "Keep the totem pop at a fixed rotation position.", false);
            addBoolean(descriptor, owner, settings, "disableRotations", "Disable rotations",
                    "Disable totem pop rotations.", false);
            addBoolean(descriptor, owner, settings, "staticSize", "Static pop size",
                    "Keep the pop effect at a static size.", false);
            addBoolean(descriptor, owner, settings, "enableTotemSizeChange", "Animate held totem size",
                    "Enable the animated held-totem size effect.", false);
            addDecimal(descriptor, owner, settings, "totemSizeChangeSpeed", "Size animation speed",
                    "Speed of the held-totem size animation.", 1.0, 0.1, 5.0);
            addDecimal(descriptor, owner, settings, "minTotemSize", "Minimum totem size",
                    "Minimum scale used by the held-totem size animation.", 0.5, 0.05, 2.0);
            addDecimal(descriptor, owner, settings, "maxTotemSize", "Maximum totem size",
                    "Maximum scale used by the held-totem size animation.", 1.0, 0.05, 2.0);
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Class<?> owner, Object settings,
            String fieldName, String name, String description, boolean defaultValue)
            throws ReflectiveOperationException {
        var field = settings.getClass().getField(fieldName);
        descriptor.setting(SettingDefinition.bool(IntegrationReflection.snake(fieldName), name, description,
                defaultValue,
                () -> {
                    try { return field.getBoolean(settings); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    try {
                        field.setBoolean(settings, value);
                        IntegrationReflection.saveStatic(owner, "saveSettings");
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void addInteger(ModDescriptor.Builder descriptor, Class<?> owner, Object settings,
            String fieldName, String name, String description, int defaultValue, int minimum, int maximum)
            throws ReflectiveOperationException {
        var field = settings.getClass().getField(fieldName);
        descriptor.setting(SettingDefinition.integer(IntegrationReflection.snake(fieldName), name, description,
                defaultValue, minimum, maximum,
                () -> {
                    try { return field.getInt(settings); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    try {
                        field.setInt(settings, value);
                        IntegrationReflection.saveStatic(owner, "saveSettings");
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static void addDecimal(ModDescriptor.Builder descriptor, Class<?> owner, Object settings,
            String fieldName, String name, String description, double defaultValue, double minimum, double maximum)
            throws ReflectiveOperationException {
        var field = settings.getClass().getField(fieldName);
        descriptor.setting(SettingDefinition.decimal(IntegrationReflection.snake(fieldName), name, description,
                defaultValue, minimum, maximum,
                () -> {
                    try { return ((Number) field.get(settings)).doubleValue(); }
                    catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                },
                value -> {
                    if (fieldName.equals("minTotemSize")
                            && value > ((Number) readField(settings, "maxTotemSize")).doubleValue()) {
                        throw new IllegalArgumentException("Minimum totem size cannot exceed maximum size");
                    }
                    if (fieldName.equals("maxTotemSize")
                            && value < ((Number) readField(settings, "minTotemSize")).doubleValue()) {
                        throw new IllegalArgumentException("Maximum totem size cannot be below minimum size");
                    }
                    try {
                        field.setFloat(settings, value.floatValue());
                        IntegrationReflection.saveStatic(owner, "saveSettings");
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }));
    }

    private static Object readField(Object owner, String name) {
        try { return owner.getClass().getField(name).get(owner); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
}
