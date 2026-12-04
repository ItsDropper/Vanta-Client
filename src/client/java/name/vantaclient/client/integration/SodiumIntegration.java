package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Bridges Sodium's live configuration model into Vanta's existing settings API.
 * Sodium remains an optional runtime dependency; reflection makes unsupported versions fail closed.
 */
final class SodiumIntegration {
    private static final String CONFIG_MANAGER =
            "net.caffeinemc.mods.sodium.client.config.ConfigManager";
    private static final String CONFIG_ID = "sodium";

    private SodiumIntegration() {}

    /** Returns null until Sodium has finished building its configuration model. */
    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded(CONFIG_ID)) return null;

        try {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            if (loader == null) loader = SodiumIntegration.class.getClassLoader();
            Class<?> manager = Class.forName(CONFIG_MANAGER, false, loader);
            Object config = manager.getField("CONFIG").get(null);
            if (config == null) return null;

            List<?> modOptions = (List<?>) invoke(config, "getModOptions");
            Object sodiumOptions = modOptions.stream()
                    .filter(options -> CONFIG_ID.equals(invokeQuietly(options, "configId")))
                    .findFirst().orElse(null);
            if (sodiumOptions == null) return null;

            List<SettingDefinition<?>> settings = collectSettings(config, sodiumOptions);
            if (settings.isEmpty()) return null;

            String version = "";
            try {
                Class<?> sodium = Class.forName(
                        "net.caffeinemc.mods.sodium.client.SodiumClientMod", false, loader);
                Object value = invoke(sodium, "getVersion");
                version = value == null ? "" : value.toString();
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // Version metadata is optional; the live config model is authoritative.
            }

            ModDescriptor.Builder descriptor = ModDescriptor.builder(CONFIG_ID, "Sodium")
                    .description("Sodium rendering, quality and performance settings.")
                    .version(version);
            settings.forEach(descriptor::setting);
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            System.err.println("[Vanta Client] Sodium settings integration is unavailable: "
                    + safeMessage(exception));
            return null;
        }
    }

    private static List<SettingDefinition<?>> collectSettings(Object config, Object sodiumOptions)
            throws ReflectiveOperationException {
        List<SettingDefinition<?>> result = new ArrayList<>();
        List<?> pages = (List<?>) invoke(sodiumOptions, "pages");
        for (Object page : pages) {
            Object pageGroups = invokeQuietly(page, "groups");
            if (!(pageGroups instanceof List<?> groups)) continue;
            String pageName = componentText(invokeQuietly(page, "name"));
            for (Object group : groups) {
                String groupName = componentText(invokeQuietly(group, "name"));
                Object groupOptions = invokeQuietly(group, "options");
                if (!(groupOptions instanceof List<?> options)) continue;
                for (Object option : options) {
                    SettingDefinition<?> setting = createSetting(config, option, pageName, groupName);
                    if (setting != null) result.add(setting);
                }
            }
        }
        result.sort(Comparator.comparing(SettingDefinition::name, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(result);
    }

    private static SettingDefinition<?> createSetting(
            Object config, Object option, String pageName, String groupName) {
        try {
            if (!hasVisibleControl(option)) return null;

            Object current = invoke(option, "getValidatedValue");
            if (current == null) return null;

            Object identifier = readField(option, "id");
            String id = identifier.toString().toLowerCase(Locale.ROOT)
                    .replace(':', '.').replace('/', '.');
            if (!id.matches("[a-z0-9][a-z0-9_.-]{0,63}")) return null;

            String rawName = componentText(invoke(option, "getName"));
            String name = rawName.isBlank() ? id : rawName;
            if (!groupName.isBlank()) name = groupName + " · " + name;
            if (!pageName.isBlank()) name = pageName + " / " + name;

            String description = "";
            try {
                description = componentText(invoke(option, "getTooltip"));
            } catch (ReflectiveOperationException ignored) {
                // Tooltips are optional and can be dynamic.
            }

            Object defaultValue = current;
            try {
                Object defaultProvider = invoke(option, "getDefaultValue");
                defaultValue = invoke(defaultProvider, "get", config);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // Current value is a safe reset target when a default cannot be read.
            }
            if (defaultValue == null || !current.getClass().isInstance(defaultValue)) {
                defaultValue = current;
            }

            final Object optionId = identifier;
            final Object defaultSettingValue = defaultValue;
            Supplier<Object> getter = () -> invokeUnchecked(option, "getValidatedValue");
            Consumer<Object> setter = value -> {
                invokeUnchecked(option, "modifyValue", value);
                invokeUnchecked(config, "applyAllOptions");
            };

            if (current instanceof Boolean) {
                return SettingDefinition.bool(id, name, description, (Boolean) defaultSettingValue,
                        () -> (Boolean) getter.get(), value -> setter.accept(value));
            }
            if (current instanceof Integer) {
                int[] range = integerRange(option);
                if (range == null || (Integer) defaultSettingValue < range[0]
                        || (Integer) defaultSettingValue > range[1]) return null;
                return SettingDefinition.integer(id, name, description, (Integer) defaultSettingValue,
                        range[0], range[1], () -> (Integer) getter.get(), value -> setter.accept(value));
            }
            if (current instanceof Enum<?> enumeration) {
                List<String> choices = enumChoices(option, config, enumeration);
                if (choices.isEmpty() || !choices.contains(((Enum<?>) defaultSettingValue).name())) {
                    return null;
                }
                Class enumClass = enumeration.getDeclaringClass();
                return SettingDefinition.choice(id, name, description, choices,
                        ((Enum<?>) defaultSettingValue).name(),
                        () -> ((Enum<?>) getter.get()).name(),
                        value -> setter.accept(Enum.valueOf(enumClass, value)));
            }
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            // An unsupported or malformed option must not hide the rest of Sodium's settings.
            return null;
        }
    }

    /** Sodium's current API exposes controls through getControl(), not showControl(). */
    private static boolean hasVisibleControl(Object option) throws ReflectiveOperationException {
        try {
            if (Boolean.TRUE.equals(invoke(option, "shouldHideControl"))) return false;
        } catch (NoSuchMethodException ignored) {
            // Older Sodium releases do not expose conditional control visibility.
        }
        try {
            return invoke(option, "getControl") != null;
        } catch (NoSuchMethodException ignored) {
            // Compatibility with older builds which exposed showControl().
            return Boolean.TRUE.equals(invoke(option, "showControl"));
        }
    }

    private static int[] integerRange(Object option) {
        try {
            Object validator = invoke(option, "getSteppedValidator");
            int minimum = ((Number) invoke(validator, "min")).intValue();
            int maximum = ((Number) invoke(validator, "max")).intValue();
            if (minimum <= maximum && maximum - (long) minimum <= 1_000_000L) {
                return new int[] {minimum, maximum};
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // A slider without Sodium's source validator could offer values Sodium rejects.
        }
        return null;
    }

    private static List<String> enumChoices(Object option, Object config, Enum<?> current) {
        try {
            Object provider = invoke(option, "getAllowedValues");
            Object allowed = invoke(provider, "get", config);
            if (allowed instanceof Iterable<?> values) {
                List<String> choices = new ArrayList<>();
                for (Object value : values) {
                    if (value instanceof Enum<?> enumeration) choices.add(enumeration.name());
                }
                if (!choices.isEmpty()) return List.copyOf(choices);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Older Sodium builds may not expose dynamic allowed values.
        }
        Object[] constants = current.getDeclaringClass().getEnumConstants();
        if (constants == null) return List.of();
        List<String> choices = new ArrayList<>(constants.length);
        for (Object constant : constants) choices.add(((Enum<?>) constant).name());
        return List.copyOf(choices);
    }

    private static Object readField(Object target, String name) throws ReflectiveOperationException {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
                // Sodium's option ID is declared on the Option superclass.
            }
        }
        throw new NoSuchFieldException(target.getClass().getName() + "." + name);
    }

    private static Object invoke(Object target, String name, Object... arguments)
            throws ReflectiveOperationException {
        if (target == null) throw new IllegalStateException("Cannot invoke " + name + " on null");
        Class<?> type = target instanceof Class<?> clazz ? clazz : target.getClass();
        Method selected = null;
        for (Class<?> cursor = type; cursor != null && selected == null; cursor = cursor.getSuperclass()) {
            for (Method method : cursor.getDeclaredMethods()) {
                if (method.getName().equals(name) && method.getParameterCount() == arguments.length
                        && compatible(method.getParameterTypes(), arguments)) {
                    selected = method;
                    break;
                }
            }
        }
        if (selected == null) {
            for (Method method : type.getMethods()) {
                if (method.getName().equals(name) && method.getParameterCount() == arguments.length
                        && compatible(method.getParameterTypes(), arguments)) {
                    selected = method;
                    break;
                }
            }
        }
        if (selected == null) throw new NoSuchMethodException(type.getName() + "." + name);
        selected.setAccessible(true);
        return selected.invoke(target instanceof Class<?> ? null : target, arguments);
    }

    private static boolean compatible(Class<?>[] parameters, Object[] arguments) {
        for (int i = 0; i < parameters.length; i++) {
            if (arguments[i] == null) {
                if (parameters[i].isPrimitive()) return false;
                continue;
            }
            if (!wrap(parameters[i]).isAssignableFrom(arguments[i].getClass())) return false;
        }
        return true;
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

    private static Object invokeQuietly(Object target, String name) {
        try {
            return invoke(target, name);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return null;
        }
    }

    private static Object invokeUnchecked(Object target, String name, Object... arguments) {
        try {
            return invoke(target, name, arguments);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Sodium config operation failed: " + name, exception);
        }
    }

    private static String componentText(Object component) {
        return component instanceof Component text ? text.getString()
                : component == null ? "" : component.toString();
    }

    private static String safeMessage(Throwable throwable) {
        String message = throwable.getMessage();
        if (message == null || message.isBlank()) return throwable.getClass().getSimpleName();
        return message.length() > 180 ? message.substring(0, 180) : message;
    }
}
