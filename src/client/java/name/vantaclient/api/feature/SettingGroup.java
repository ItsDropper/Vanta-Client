package name.vantaclient.api.feature;

import name.vantaclient.api.setting.SettingDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A titled, optionally collapsible-by-default group of settings that may contain nested groups. */
public final class SettingGroup {
    private final String id, name, description;
    private final boolean advanced;
    private final List<SettingDefinition<?>> settings;
    private final List<SettingGroup> groups;

    private SettingGroup(Builder b) {
        id = FeatureDescriptor.requireId(b.id, "group id");
        name = FeatureDescriptor.requireText(b.name, "group name");
        description = b.description;
        advanced = b.advanced;
        settings = List.copyOf(b.settings);
        groups = List.copyOf(b.groups);
    }

    public static Builder builder(String id, String name) { return new Builder(id, name); }

    public String id() { return id; }
    public String name() { return name; }
    public String description() { return description; }
    /** Advanced groups are collapsed until the user asks for them. */
    public boolean isAdvanced() { return advanced; }
    public List<SettingDefinition<?>> settings() { return settings; }
    public List<SettingGroup> groups() { return groups; }

    /** Every setting in this group and its nested groups, depth first. */
    public List<SettingDefinition<?>> allSettings() {
        List<SettingDefinition<?>> all = new ArrayList<>(settings);
        for (SettingGroup group : groups) all.addAll(group.allSettings());
        return List.copyOf(all);
    }

    public static final class Builder {
        private final String id, name;
        private String description = "";
        private boolean advanced;
        private final List<SettingDefinition<?>> settings = new ArrayList<>();
        private final List<SettingGroup> groups = new ArrayList<>();

        private Builder(String id, String name) { this.id = id; this.name = name; }

        public Builder description(String value) { description = value == null ? "" : value; return this; }
        public Builder advanced(boolean value) { advanced = value; return this; }
        public Builder setting(SettingDefinition<?> value) {
            settings.add(Objects.requireNonNull(value, "setting")); return this;
        }
        public Builder group(SettingGroup value) {
            groups.add(Objects.requireNonNull(value, "group")); return this;
        }
        public SettingGroup build() { return new SettingGroup(this); }
    }
}
