package name.vantaclient.client.integration;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class IntegrationReflection {
    private IntegrationReflection() {}

    static Class<?> type(String name) throws ReflectiveOperationException {
        return Class.forName(name);
    }

    static Object staticField(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getField(name);
        return field.get(null);
    }

    static Object field(Object owner, String name) throws ReflectiveOperationException {
        return owner.getClass().getField(name).get(owner);
    }

    static void setField(Object owner, String name, Object value) throws ReflectiveOperationException {
        owner.getClass().getField(name).set(owner, value);
    }

    static Object invokeStatic(Class<?> owner, String name, Object... arguments)
            throws ReflectiveOperationException {
        Method method = findMethod(owner, name, arguments);
        if (!Modifier.isStatic(method.getModifiers())) {
            throw new NoSuchMethodException(owner.getName() + "." + name + " is not static");
        }
        return method.invoke(null, arguments);
    }

    static Object invoke(Object owner, String name, Object... arguments)
            throws ReflectiveOperationException {
        return findMethod(owner.getClass(), name, arguments).invoke(owner, arguments);
    }

    static Object invokeUnchecked(Object owner, String name, Object... arguments) {
        try {
            return invoke(owner, name, arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static Method findMethod(Class<?> owner, String name, Object... arguments)
            throws NoSuchMethodException {
        for (Method method : owner.getMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != arguments.length) continue;
            Class<?>[] parameters = method.getParameterTypes();
            boolean matches = true;
            for (int i = 0; i < parameters.length; i++) {
                if (!compatible(parameters[i], arguments[i])) {
                    matches = false;
                    break;
                }
            }
            if (matches) return method;
        }
        throw new NoSuchMethodException(owner.getName() + "." + name);
    }

    private static boolean compatible(Class<?> parameter, Object value) {
        if (value == null) return !parameter.isPrimitive();
        if (parameter.isInstance(value)) return true;
        if (!parameter.isPrimitive()) return false;
        return (parameter == boolean.class && value instanceof Boolean)
                || (parameter == int.class && value instanceof Integer)
                || (parameter == long.class && value instanceof Long)
                || (parameter == float.class && value instanceof Float)
                || (parameter == double.class && value instanceof Double)
                || (parameter == short.class && value instanceof Short)
                || (parameter == byte.class && value instanceof Byte)
                || (parameter == char.class && value instanceof Character);
    }

    static String enumName(Object value) {
        if (!(value instanceof Enum<?> enumValue)) {
            throw new IllegalArgumentException("Expected enum value, got " + value);
        }
        return enumValue.name();
    }

    static List<String> enumNames(Class<?> enumClass) {
        if (!enumClass.isEnum()) throw new IllegalArgumentException("Not an enum: " + enumClass.getName());
        return Arrays.stream(enumClass.getEnumConstants())
                .map(value -> ((Enum<?>) value).name()).toList();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static Object enumValue(Class<?> enumClass, String name) {
        if (!enumClass.isEnum()) throw new IllegalArgumentException("Not an enum: " + enumClass.getName());
        return Enum.valueOf((Class<? extends Enum>) enumClass, name);
    }

    static String version(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("");
    }

    static String snake(String value) {
        return value.replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .replace('.', '_').replace('-', '_').toLowerCase(Locale.ROOT);
    }

    static String humanize(String value) {
        return snake(value).replace('_', ' ');
    }

    static void save(Object config) {
        try {
            invoke(config, "save");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not save " + config.getClass().getSimpleName() + " configuration", e);
        }
    }

    static void saveStatic(Class<?> owner, String method) {
        try {
            invokeStatic(owner, method);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not save " + owner.getSimpleName() + " configuration", e);
        }
    }

    static List<Object> arrayValues(Object array) {
        if (array == null || !array.getClass().isArray()) return List.of();
        List<Object> values = new ArrayList<>();
        for (int i = 0; i < java.lang.reflect.Array.getLength(array); i++) {
            values.add(java.lang.reflect.Array.get(array, i));
        }
        return values;
    }
}
