package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/** Optional bridge to Iris' public config API and persisted video configuration. */
final class IrisIntegration {
    private IrisIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return null;
        try {
            Object config = callStatic("net.irisshaders.iris.Iris", "getIrisConfig");
            if (config == null) return null;
            Object api = callStatic("net.irisshaders.iris.api.v0.IrisApi", "getInstance");
            Object apiConfig = call(api, "getConfig");
            Object videoSettings = Class.forName(
                    "net.irisshaders.iris.gui.option.IrisVideoSettings").getDeclaredConstructor().newInstance();

            ModDescriptor.Builder descriptor = ModDescriptor.builder("iris", "Iris")
                    .description("Iris shader, debug and rendering configuration.")
                    .version(String.valueOf(callStatic("net.irisshaders.iris.Iris", "getVersion")));

            descriptor.setting(SettingDefinition.bool(
                    "shaders_enabled", "Shaders enabled", "Enable or disable the active shader pack.",
                    (Boolean) call(apiConfig, "areShadersEnabled"),
                    () -> (Boolean) callUnchecked(apiConfig, "areShadersEnabled"),
                    value -> callUnchecked(apiConfig, "setShadersEnabledAndApply", value)));

            descriptor.setting(SettingDefinition.bool(
                    "debug_options", "Debug options", "Enable Iris' additional shader and OpenGL diagnostics.",
                    (Boolean) call(config, "areDebugOptionsEnabled"),
                    () -> (Boolean) callUnchecked(config, "areDebugOptionsEnabled"),
                    value -> callUncheckedStatic("net.irisshaders.iris.Iris", "setDebug", value)));

            descriptor.setting(SettingDefinition.bool(
                    "allow_unknown_shaders", "Allow unknown shaders",
                    "Allow shader packs to use core shaders that Iris does not recognize.",
                    (Boolean) call(config, "shouldAllowUnknownShaders"),
                    () -> (Boolean) callUnchecked(config, "shouldAllowUnknownShaders"),
                    value -> callUnchecked(config, "setUnknown", value)));

            Class<?> videoClass = Class.forName("net.irisshaders.iris.gui.option.IrisVideoSettings");
            Field shadowDistance = videoClass.getField("shadowDistance");
            int shadowDefault = 32;
            descriptor.setting(SettingDefinition.integer(
                    "shadow_distance", "Shadow distance", "Maximum distance used for shader shadow rendering.",
                    shadowDefault, 0, 32,
                    () -> readInt(shadowDistance, null),
                    value -> {
                        write(shadowDistance, null, value);
                        callUnchecked(config, "save");
                    }).unit(" chunks"));

            Field colorSpace = videoClass.getField("colorSpace");
            Object currentColorSpace = colorSpace.get(null);
            if (currentColorSpace instanceof Enum<?> color) {
                List<String> choices = Arrays.stream(color.getDeclaringClass().getEnumConstants())
                        .map(value -> ((Enum<?>) value).name()).toList();
                descriptor.setting(SettingDefinition.choice(
                        "color_space", "Color space", "Output color space used by Iris.",
                        choices, color.name(),
                        () -> ((Enum<?>) read(colorSpace, null)).name(),
                        value -> {
                            @SuppressWarnings({"rawtypes", "unchecked"})
                            Object selected = Enum.valueOf((Class) color.getDeclaringClass(), value);
                            write(colorSpace, null, selected);
                            callUnchecked(config, "save");
                        }));
            }

            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Iris may still be initializing; discovery retries on subsequent client ticks.
            return null;
        }
    }

    private static Object callStatic(String className, String method, Object... args)
            throws ReflectiveOperationException {
        return call(Class.forName(className), method, args);
    }

    private static Object call(Object target, String name, Object... args)
            throws ReflectiveOperationException {
        Class<?> type = target instanceof Class<?> c ? c : target.getClass();
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == args.length) {
                method.setAccessible(true);
                return method.invoke(target instanceof Class<?> ? null : target, args);
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }

    private static Object callUnchecked(Object target, String method, Object... args) {
        try { return call(target, method, args); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static void callUncheckedStatic(String owner, String method, Object... args) {
        try { callStatic(owner, method, args); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static Object read(Field field, Object target) {
        try { return field.get(target); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    private static int readInt(Field field, Object target) {
        return ((Number) read(field, target)).intValue();
    }

    private static void write(Field field, Object target, Object value) {
        try { field.set(target, value); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }
}
