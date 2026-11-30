package name.vantaclient.client.gui.components.settings;

import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.feature.FeatureDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import name.vantaclient.client.feature.Feature;
import name.vantaclient.client.integration.BuiltInFeatures;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapts the registered setting definitions of a built-in feature to the widget-based settings
 * used by the legacy click GUI and the HUD editor. It holds no definitions of its own; the single
 * source of truth is {@link BuiltInFeatures}.
 */
public final class SettingRegistry {
    private SettingRegistry() {}

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List<Setting> getSettings(Feature feature) {
        List<Setting> settings = new ArrayList<>();
        FeatureDescriptor descriptor = VantaClientApi.features()
                .find(BuiltInFeatures.OWNER, BuiltInFeatures.idOf(feature));
        if (descriptor == null) return settings;
        for (SettingDefinition definition : descriptor.allSettings()) {
            String unit = definition.unit().trim();
            switch (definition.type()) {
                case BOOLEAN -> settings.add(new BooleanSetting(definition.name(),
                        () -> Boolean.TRUE.equals(definition.value()),
                        value -> definition.set(value)));
                case INTEGER, DECIMAL -> settings.add(new SliderSetting(definition.name(),
                        definition.minimum(), definition.maximum(), unit,
                        () -> ((Number) definition.value()).doubleValue(),
                        value -> definition.set(definition.type() == SettingDefinition.Type.INTEGER
                                ? (Object) Integer.valueOf((int) Math.round(value))
                                : (Object) Double.valueOf(value))));
                case CHOICE -> settings.add(new ChoiceSetting(definition.name(), definition.options(),
                        () -> (String) definition.value(), value -> definition.set(value)));
                default -> { }
            }
        }
        return settings;
    }
}
