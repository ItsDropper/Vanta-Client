package name.vantaclient.api.setting;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Public, Minecraft-independent description and binding for one mod setting. */
public final class SettingDefinition<T> {
    public enum Type { BOOLEAN, INTEGER, DECIMAL, STRING, ENUM, CHOICE }

    private final String id, name, description;
    private final Type type;
    private final Class<T> valueClass;
    private final T defaultValue;
    private final Supplier<T> getter;
    private final Consumer<T> setter;
    private final Predicate<T> validator;
    private final Double minimum, maximum;
    private final List<String> options;
    private final List<String> keywords;
    private final boolean advanced;
    private final BooleanSupplier visibility;
    private final String unit;

    private SettingDefinition(String id, String name, String description, Type type,
            Class<T> valueClass, T defaultValue, Supplier<T> getter, Consumer<T> setter,
            Predicate<T> validator, Double minimum, Double maximum, List<String> options) {
        this(id, name, description, type, valueClass, defaultValue, getter, setter, validator,
                minimum, maximum, options, List.of(), false, () -> true, "");
    }

    private SettingDefinition(String id, String name, String description, Type type,
            Class<T> valueClass, T defaultValue, Supplier<T> getter, Consumer<T> setter,
            Predicate<T> validator, Double minimum, Double maximum, List<String> options,
            List<String> keywords, boolean advanced, BooleanSupplier visibility, String unit) {
        this.id = requireId(id);
        this.name = requireText(name, "name");
        this.description = description == null ? "" : description;
        this.type = Objects.requireNonNull(type, "type");
        this.valueClass = Objects.requireNonNull(valueClass, "valueClass");
        this.defaultValue = Objects.requireNonNull(defaultValue, "defaultValue");
        this.getter = Objects.requireNonNull(getter, "getter");
        this.setter = Objects.requireNonNull(setter, "setter");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.minimum = minimum;
        this.maximum = maximum;
        this.options = List.copyOf(options);
        this.keywords = List.copyOf(keywords);
        this.advanced = advanced;
        this.visibility = Objects.requireNonNull(visibility, "visibility");
        this.unit = unit == null ? "" : unit;
        if (!valueClass.isInstance(defaultValue) || !validator.test(defaultValue))
            throw new IllegalArgumentException("Invalid default value for setting: " + id);
    }

    public static SettingDefinition<Boolean> bool(String id, String name, String description,
            boolean defaultValue, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        return new SettingDefinition<>(id, name, description, Type.BOOLEAN, Boolean.class,
                defaultValue, getter, setter, Objects::nonNull, null, null, List.of());
    }

    public static SettingDefinition<Integer> integer(String id, String name, String description,
            int defaultValue, int minimum, int maximum,
            Supplier<Integer> getter, Consumer<Integer> setter) {
        if (minimum > maximum) throw new IllegalArgumentException("minimum exceeds maximum");
        return new SettingDefinition<>(id, name, description, Type.INTEGER, Integer.class,
                defaultValue, getter, setter,
                v -> v != null && v >= minimum && v <= maximum,
                (double) minimum, (double) maximum, List.of());
    }

    public static SettingDefinition<Double> decimal(String id, String name, String description,
            double defaultValue, double minimum, double maximum,
            Supplier<Double> getter, Consumer<Double> setter) {
        if (!Double.isFinite(minimum) || !Double.isFinite(maximum) || minimum > maximum)
            throw new IllegalArgumentException("Invalid numeric range");
        return new SettingDefinition<>(id, name, description, Type.DECIMAL, Double.class,
                defaultValue, getter, setter,
                v -> v != null && Double.isFinite(v) && v >= minimum && v <= maximum,
                minimum, maximum, List.of());
    }

    public static SettingDefinition<String> string(String id, String name, String description,
            String defaultValue, int maximumLength,
            Supplier<String> getter, Consumer<String> setter) {
        if (maximumLength < 0) throw new IllegalArgumentException("Negative maximumLength");
        return new SettingDefinition<>(id, name, description, Type.STRING, String.class,
                defaultValue, getter, setter,
                v -> v != null && v.length() <= maximumLength,
                null, (double) maximumLength, List.of());
    }

    public static <E extends Enum<E>> SettingDefinition<E> enumeration(String id, String name,
            String description, Class<E> enumClass, E defaultValue,
            Supplier<E> getter, Consumer<E> setter) {
        Objects.requireNonNull(enumClass, "enumClass");
        List<String> options = java.util.Arrays.stream(enumClass.getEnumConstants())
                .map(Enum::name).toList();
        return new SettingDefinition<>(id, name, description, Type.ENUM, enumClass,
                defaultValue, getter, setter,
                v -> v != null && enumClass.isInstance(v), null, null, options);
    }

    /** A fixed list of string options; the value must be one of {@code options}. */
    public static SettingDefinition<String> choice(String id, String name, String description,
            List<String> options, String defaultValue,
            Supplier<String> getter, Consumer<String> setter) {
        List<String> copy = List.copyOf(Objects.requireNonNull(options, "options"));
        if (copy.isEmpty()) throw new IllegalArgumentException("A choice needs at least one option");
        return new SettingDefinition<>(id, name, description, Type.CHOICE, String.class,
                defaultValue, getter, setter, copy::contains, null, null, copy);
    }

    /** Returns a copy that is hidden until the user opens the advanced section. */
    public SettingDefinition<T> advanced() {
        return new SettingDefinition<>(id, name, description, type, valueClass, defaultValue,
                getter, setter, validator, minimum, maximum, options, keywords, true, visibility, unit);
    }

    /** Returns a copy with extra search terms (matched case-insensitively). */
    public SettingDefinition<T> keywords(String... terms) {
        return new SettingDefinition<>(id, name, description, type, valueClass, defaultValue,
                getter, setter, validator, minimum, maximum, options,
                List.of(terms), advanced, visibility, unit);
    }

    /** Returns a copy with a display unit such as "%" or " chunks" (shown next to numeric values). */
    public SettingDefinition<T> unit(String text) {
        return new SettingDefinition<>(id, name, description, type, valueClass, defaultValue,
                getter, setter, validator, minimum, maximum, options, keywords, advanced,
                visibility, text);
    }

    /** Returns a copy shown only while {@code condition} is true (evaluated on the client thread). */
    public SettingDefinition<T> visibleWhen(BooleanSupplier condition) {
        return new SettingDefinition<>(id, name, description, type, valueClass, defaultValue,
                getter, setter, validator, minimum, maximum, options, keywords, advanced, condition, unit);
    }

    public String id() { return id; }
    public String name() { return name; }
    public String description() { return description; }
    public Type type() { return type; }
    public Class<T> valueClass() { return valueClass; }
    public T defaultValue() { return defaultValue; }
    public Double minimum() { return minimum; }
    public Double maximum() { return maximum; }
    public List<String> options() { return options; }
    public List<String> keywords() { return keywords; }
    public String unit() { return unit; }
    public boolean isAdvanced() { return advanced; }
    /** Whether the setting should currently be shown. A throwing condition counts as visible. */
    public boolean isVisible() {
        try { return visibility.getAsBoolean(); } catch (RuntimeException e) { return true; }
    }
    /** True when the current value differs from the default. */
    public boolean isModified() { return !Objects.equals(value(), defaultValue); }
    /** Applies the default value through the setter. */
    public void reset() { set(defaultValue); }

    public T value() {
        T current = getter.get();
        return current != null && valueClass.isInstance(current) && validator.test(current)
                ? current : defaultValue;
    }

    public void set(T value) {
        if (value == null || !valueClass.isInstance(value) || !validator.test(value))
            throw new IllegalArgumentException("Invalid value for setting: " + id);
        setter.accept(value);
    }

    private static String requireId(String value) {
        String id = requireText(value, "id");
        if (!id.matches("[a-z0-9][a-z0-9_.-]{0,63}"))
            throw new IllegalArgumentException("Invalid setting id: " + id);
        return id;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank())
            throw new IllegalArgumentException(field + " must not be blank");
        return value.trim();
    }
}
