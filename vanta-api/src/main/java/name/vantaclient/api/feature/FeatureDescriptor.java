package name.vantaclient.api.feature;

import name.vantaclient.api.setting.SettingDefinition;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Immutable description of one feature: something a mod does that the player can switch on or
 * off, bind to a key and configure. A feature is identified by its owning mod id plus its own id.
 * The descriptor holds no Minecraft types, so it can be built and tested without the game.
 */
public final class FeatureDescriptor {
    static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,63}");

    private final String ownerModId, id, name, description, icon, category, defaultKeybind;
    private final List<String> keywords;
    private final Supplier<Boolean> enabledGetter;
    private final Consumer<Boolean> enabledSetter;
    private final BooleanSupplier availability;
    private final List<SettingDefinition<?>> settings;
    private final List<SettingGroup> groups;
    private final List<String> components;

    private FeatureDescriptor(Builder b) {
        ownerModId = requireId(b.ownerModId, "owner mod id");
        id = requireId(b.id, "feature id");
        name = requireText(b.name, "name");
        description = b.description;
        icon = b.icon;
        category = requireText(b.category, "category");
        defaultKeybind = b.defaultKeybind;
        keywords = List.copyOf(b.keywords);
        if ((b.enabledGetter == null) != (b.enabledSetter == null))
            throw new IllegalArgumentException("Feature " + id + ": toggle needs both getter and setter");
        enabledGetter = b.enabledGetter;
        enabledSetter = b.enabledSetter;
        availability = b.availability;
        settings = List.copyOf(b.settings);
        groups = List.copyOf(b.groups);
        components = List.copyOf(b.components);
        Set<String> seen = new HashSet<>();
        for (SettingDefinition<?> setting : allSettings()) {
            if (!seen.add(setting.id()))
                throw new IllegalArgumentException("Duplicate setting id '" + setting.id()
                        + "' in feature " + ownerModId + ":" + id);
        }
    }

    public static Builder builder(String ownerModId, String id, String name) {
        return new Builder(ownerModId, id, name);
    }

    /** Stable registry key: {@code ownerModId:id}. */
    public String key() { return ownerModId + ":" + id; }
    public String ownerModId() { return ownerModId; }
    public String id() { return id; }
    public String name() { return name; }
    public String description() { return description; }
    /** Optional classpath path of a PNG icon (for example {@code /assets/mymod/icons/zoom.png}); may be empty. */
    public String icon() { return icon; }
    /** Free-form category label such as "Visual" or "HUD". */
    public String category() { return category; }
    /** Minecraft key translation key (for example {@code key.keyboard.z}) or empty for none. */
    public String defaultKeybind() { return defaultKeybind; }
    public List<String> keywords() { return keywords; }
    public List<SettingDefinition<?>> settings() { return settings; }
    public List<SettingGroup> groups() { return groups; }
    /**
     * Ids of custom UI components shown on the feature's page after its settings. The client
     * resolves them with {@code FeatureComponents}, keyed by owner mod id and component id.
     */
    public List<String> components() { return components; }

    /** Settings directly on the feature plus those in nested groups. */
    public List<SettingDefinition<?>> allSettings() {
        List<SettingDefinition<?>> all = new ArrayList<>(settings);
        for (SettingGroup group : groups) all.addAll(group.allSettings());
        return List.copyOf(all);
    }

    public boolean hasToggle() { return enabledGetter != null; }

    /** Current enabled state; features without a toggle report {@code true}. */
    public boolean isEnabled() { return enabledGetter == null || Boolean.TRUE.equals(enabledGetter.get()); }

    public void setEnabled(boolean enabled) {
        if (enabledSetter == null) throw new IllegalStateException("Feature has no toggle: " + key());
        enabledSetter.accept(enabled);
    }

    /** Whether the feature can be used right now. A throwing check counts as available. */
    public boolean isAvailable() {
        try { return availability.getAsBoolean(); } catch (RuntimeException e) { return true; }
    }

    /** True when the query matches the name, description, category, keywords or any setting. */
    public boolean matches(String query) {
        if (query == null || query.isBlank()) return true;
        String needle = query.toLowerCase(Locale.ROOT).trim();
        if (contains(name, needle) || contains(description, needle) || contains(category, needle)) return true;
        for (String keyword : keywords) if (contains(keyword, needle)) return true;
        for (SettingDefinition<?> setting : allSettings()) {
            if (contains(setting.name(), needle) || contains(setting.description(), needle)) return true;
            for (String keyword : setting.keywords()) if (contains(keyword, needle)) return true;
        }
        return false;
    }

    private static boolean contains(String haystack, String needle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(needle);
    }

    static String requireId(String value, String field) {
        if (value == null || !ID.matcher(value).matches())
            throw new IllegalArgumentException("Invalid " + field + ": " + value);
        return value;
    }

    static String requireText(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + " must not be blank");
        return value.trim();
    }

    public static final class Builder {
        private final String ownerModId, id, name;
        private String description = "", icon = "", category = "Misc", defaultKeybind = "";
        private final List<String> keywords = new ArrayList<>();
        private Supplier<Boolean> enabledGetter;
        private Consumer<Boolean> enabledSetter;
        private BooleanSupplier availability = () -> true;
        private final List<SettingDefinition<?>> settings = new ArrayList<>();
        private final List<SettingGroup> groups = new ArrayList<>();
        private final List<String> components = new ArrayList<>();

        private Builder(String ownerModId, String id, String name) {
            this.ownerModId = ownerModId; this.id = id; this.name = name;
        }

        public Builder description(String value) { description = value == null ? "" : value; return this; }
        public Builder icon(String value) { icon = value == null ? "" : value; return this; }
        public Builder category(String value) { category = value; return this; }
        public Builder keywords(String... values) { keywords.addAll(List.of(values)); return this; }
        public Builder defaultKeybind(String translationKey) {
            defaultKeybind = translationKey == null ? "" : translationKey; return this;
        }
        /** Makes the feature switchable. The setter is responsible for persisting the change. */
        public Builder toggle(Supplier<Boolean> getter, Consumer<Boolean> setter) {
            enabledGetter = Objects.requireNonNull(getter, "getter");
            enabledSetter = Objects.requireNonNull(setter, "setter");
            return this;
        }
        public Builder availableWhen(BooleanSupplier condition) {
            availability = Objects.requireNonNull(condition, "condition"); return this;
        }
        public Builder setting(SettingDefinition<?> value) {
            settings.add(Objects.requireNonNull(value, "setting")); return this;
        }
        public Builder group(SettingGroup value) {
            groups.add(Objects.requireNonNull(value, "group")); return this;
        }
        /** Adds a custom component reference; register its factory with {@code FeatureComponents}. */
        public Builder component(String componentId) {
            components.add(requireId(componentId, "component id")); return this;
        }
        public FeatureDescriptor build() { return new FeatureDescriptor(this); }
    }
}
