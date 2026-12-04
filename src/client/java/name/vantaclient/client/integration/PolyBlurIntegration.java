package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.util.List;

final class PolyBlurIntegration {
    private static final List<String> BLUR_TYPES = List.of("Phosphor", "Unity", "Hybrid");
    private static final List<String> PHOSPHOR_MODES = List.of("Weighted Max", "Linear Mix", "Alpha Decay");

    private PolyBlurIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("polyblur")) return null;
        try {
            Class<?> configClass = Class.forName("org.polyfrost.polyblur.client.PolyBlurConfig");
            Object config = IntegrationReflection.staticField(configClass, "INSTANCE");
            IntegrationReflection.invoke(config, "preload");
            Object tree = IntegrationReflection.invoke(config, "getTree");

            ModDescriptor.Builder descriptor = ModDescriptor.builder("polyblur", "PolyBlur")
                    .description("Motion blur, phosphor trails and hand blur configuration.")
                    .version(IntegrationReflection.version("polyblur"));

            Object enabled = property(tree, "isEnabled");
            addBoolean(descriptor, config, enabled, "enabled", "Enabled",
                    "Turns PolyBlur on or off.", true);

            Object blurType = property(tree, "blurType");
            addDropdown(descriptor, config, blurType, "blur_type", "Blur type",
                    "Phosphor smears previous frames, Unity blurs camera movement, and Hybrid combines both.",
                    BLUR_TYPES, 2);

            Object phosphorMode = property(tree, "phosphorMode");
            addDropdown(descriptor, config, phosphorMode, "phosphor_mode", "Phosphor mode",
                    "How each frame blends with the previous frame.", PHOSPHOR_MODES, 2)
                    .visibleWhen(() -> readInteger(blurType) != 1);

            Object strength = property(tree, "strength");
            addDecimal(descriptor, config, strength, "strength", "Blur strength",
                    "Overall blur strength.", 3.0, 1.0, 10.0);
            Object handStrength = property(tree, "handBlurStrength");
            addDecimal(descriptor, config, handStrength, "hand_blur_strength", "Hand blur strength",
                    "Blur strength applied to the held item in Hybrid mode.", 5.0, 1.0, 10.0)
                    .visibleWhen(() -> readInteger(blurType) == 2);
            Object samples = property(tree, "motionBlurSamples");
            addDecimal(descriptor, config, samples, "motion_blur_samples", "Motion blur samples",
                    "Number of samples used to build the motion blur. Higher values cost more performance.",
                    16.0, 4.0, 32.0);

            addBoolean(descriptor, config, property(tree, "velocityBuffer"), "velocity_buffer",
                    "Velocity buffer", "Track per-pixel movement for more accurate blur.", true);
            addBoolean(descriptor, config, property(tree, "translationParallax"), "translation_parallax",
                    "Translation parallax", "Apply blur when walking, not only when turning the camera.", true);
            addBoolean(descriptor, config, property(tree, "blurHand"), "blur_hand",
                    "Blur hand", "Blur the held item together with the world.", true)
                    .visibleWhen(() -> readInteger(blurType) != 2);
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static Object property(Object tree, String name) throws ReflectiveOperationException {
        Object property = IntegrationReflection.invoke(tree, "getProp", name);
        if (property == null) throw new IllegalStateException("Missing PolyBlur config property: " + name);
        return property;
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Object config, Object property,
            String id, String name, String description, boolean defaultValue) {
        descriptor.setting(SettingDefinition.bool(id, name, description, defaultValue,
                () -> (Boolean) read(property),
                value -> setAndSave(config, property, value)));
    }

    private static void addDropdown(ModDescriptor.Builder descriptor, Object config, Object property,
            String id, String name, String description, List<String> choices, int defaultIndex) {
        descriptor.setting(SettingDefinition.choice(id, name, description, choices, choices.get(defaultIndex),
                () -> {
                    int index = readInteger(property);
                    return index >= 0 && index < choices.size() ? choices.get(index) : choices.get(defaultIndex);
                },
                value -> {
                    int index = choices.indexOf(value);
                    if (index < 0) throw new IllegalArgumentException("Unknown PolyBlur choice: " + value);
                    setAndSave(config, property, index);
                }));
    }

    private static SettingDefinition<Double> addDecimal(ModDescriptor.Builder descriptor, Object config,
            Object property, String id, String name, String description, double defaultValue,
            double minimum, double maximum) {
        SettingDefinition<Double> setting = SettingDefinition.decimal(id, name, description,
                defaultValue, minimum, maximum,
                () -> ((Number) read(property)).doubleValue(),
                value -> {
                    Class<?> type = propertyType(property);
                    Object converted = type == Float.class || type == float.class ? value.floatValue() : value;
                    setAndSave(config, property, converted);
                });
        descriptor.setting(setting);
        return setting;
    }

    private static Object read(Object property) {
        try { return IntegrationReflection.invoke(property, "get"); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static int readInteger(Object property) {
        return ((Number) read(property)).intValue();
    }

    private static Class<?> propertyType(Object property) {
        try { return (Class<?>) IntegrationReflection.field(property, "type"); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static void setAndSave(Object config, Object property, Object value) {
        try {
            IntegrationReflection.invoke(property, "setAs", value);
            IntegrationReflection.save(config);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not save PolyBlur setting", e);
        }
    }
}
