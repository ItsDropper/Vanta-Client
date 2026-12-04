package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

/** Optional adapter for ImmediatelyFast's live config and JSON persistence. */
final class ImmediatelyFastIntegration {
    private static final String OWNER = "net.raphimc.immediatelyfast.ImmediatelyFast";

    private ImmediatelyFastIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("immediatelyfast")) return null;
        try {
            Class<?> owner = Class.forName(OWNER);
            Object config = owner.getField("config").get(null);
            if (config == null) return null;

            ModDescriptor.Builder descriptor = ModDescriptor.builder("immediatelyfast", "ImmediatelyFast")
                    .description("Rendering optimizations and batching configuration.")
                    .version(FabricLoader.getInstance().getModContainer("immediatelyfast")
                            .map(container -> container.getMetadata().getVersion().getFriendlyString())
                            .orElse(""));

            addBoolean(descriptor, owner, config, "enhanced_batching",
                    "Enhanced batching", "Batch compatible rendering operations to reduce draw overhead.", true);
            addBoolean(descriptor, owner, config, "font_atlas_resizing",
                    "Font atlas resizing", "Allow the font atlas to grow when required.", true);
            addBoolean(descriptor, owner, config, "map_atlas_generation",
                    "Map atlas generation", "Generate map textures through the optimized atlas path.", true);
            addBoolean(descriptor, owner, config, "skip_text_translucency_sorting",
                    "Skip text translucency sorting", "Avoid sorting text render layers when the optimized path is safe.", true);
            addBoolean(descriptor, owner, config, "fast_text_lookup",
                    "Fast text lookup", "Use the optimized glyph lookup path.", true);
            addBoolean(descriptor, owner, config, "avoid_redundant_framebuffer_switching",
                    "Avoid redundant framebuffer switches", "Skip framebuffer changes that do not alter the active target.", true);
            addBoolean(descriptor, owner, config, "fix_slow_buffer_upload_on_apple_gpu",
                    "Apple GPU buffer upload fix", "Use the compatibility path for slow buffer uploads on affected Apple GPUs.", true);
            addBoolean(descriptor, owner, config, "fast_gui_layer_lookup",
                    "Fast GUI layer lookup", "Use the optimized spatial lookup for GUI render layers.", true);
            addPowerOfTwoChoice(descriptor, owner, config, "font_atlas_size",
                    "Font atlas size", "Maximum font atlas texture size.", 256, 8192);
            addPowerOfTwoChoice(descriptor, owner, config, "map_atlas_size",
                    "Map atlas size", "Maximum map atlas texture size.", 256, 8192);

            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Class<?> owner, Object config,
            String key, String name, String description, boolean defaultValue)
            throws ReflectiveOperationException {
        Field field = config.getClass().getField(key);
        if (field.getType() != boolean.class) return;
        descriptor.setting(SettingDefinition.bool(
                key, name, description, defaultValue,
                () -> get(field, config),
                value -> {
                    try {
                        field.setBoolean(config, value);
                        persist(owner, config);
                        if (key.equals("font_atlas_resizing")) invoke(owner, "createRuntimeConfig");
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException("Could not save ImmediatelyFast setting " + key, e);
                    }
                }));
    }

    private static void addPowerOfTwoChoice(ModDescriptor.Builder descriptor, Class<?> owner,
            Object config, String key, String name, String description, int minimum, int maximum)
            throws ReflectiveOperationException {
        Field field = config.getClass().getField(key);
        if (field.getType() != int.class) return;
        int current = field.getInt(config);
        if (current < minimum || current > maximum || Integer.bitCount(current) != 1) return;
        java.util.List<String> choices = new java.util.ArrayList<>();
        for (int value = minimum; value <= maximum; value <<= 1) choices.add(Integer.toString(value));
        descriptor.setting(SettingDefinition.choice(key, name, description, choices,
                Integer.toString(current),
                () -> Integer.toString(getInt(field, config)),
                value -> {
                    try {
                        int selected = Integer.parseInt(value);
                        if (selected < minimum || selected > maximum || Integer.bitCount(selected) != 1) {
                            throw new IllegalArgumentException("Invalid power-of-two atlas size: " + selected);
                        }
                        field.setInt(config, selected);
                        persist(owner, config);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException("Could not save ImmediatelyFast setting " + key, e);
                    }
                }));
    }

    private static int getInt(Field field, Object config) {
        try { return field.getInt(config); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    private static boolean get(Field field, Object config) {
        try { return field.getBoolean(config); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    private static void persist(Class<?> owner, Object config) throws ReflectiveOperationException {
        ClassLoader loader = owner.getClassLoader();
        Class<?> builderClass = Class.forName("com.google.gson.GsonBuilder", true, loader);
        Object builder = builderClass.getDeclaredConstructor().newInstance();
        invoke(builder, "setPrettyPrinting");
        Object gson = invoke(builder, "create");
        String json = (String) invoke(gson, "toJson", config);
        Path file = FabricLoader.getInstance().getConfigDir().resolve("immediatelyfast.json");
        try {
            Files.writeString(file, json);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not write ImmediatelyFast configuration", e);
        }
    }

    private static Object invoke(Object target, String name, Object... args)
            throws ReflectiveOperationException {
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != args.length) continue;
            Class<?>[] parameters = method.getParameterTypes();
            boolean compatible = true;
            for (int i = 0; i < parameters.length; i++) {
                if (args[i] == null ? parameters[i].isPrimitive()
                        : !wrap(parameters[i]).isAssignableFrom(args[i].getClass())) {
                    compatible = false;
                    break;
                }
            }
            if (compatible) return method.invoke(target, args);
        }
        throw new NoSuchMethodException(target.getClass().getName() + "." + name);
    }

    private static Class<?> wrap(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == boolean.class) return Boolean.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == double.class) return Double.class;
        if (type == float.class) return Float.class;
        if (type == short.class) return Short.class;
        if (type == byte.class) return Byte.class;
        if (type == char.class) return Character.class;
        return type;
    }
}
