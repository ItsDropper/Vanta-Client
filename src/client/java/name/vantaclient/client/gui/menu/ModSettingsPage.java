package name.vantaclient.client.gui.menu;

import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.feature.FeatureDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import name.vantaclient.client.integration.BuiltInFeatures;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.feature.Feature;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.menu.MenuIcons.Icon;
import name.vantaclient.client.init.FeatureKeybinds;
import name.vantaclient.client.integration.ModConfigDiscovery;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.Arrays;
import java.util.List;

/** Settings for one mod: stacked rows with the control on the right. */
public final class ModSettingsPage {
    private ModSettingsPage() {}

    static final int TOGGLE_WIDTH = 116;
    static final int SLIDER_WIDTH = 290;
    static final int DROPDOWN_WIDTH = 210;
    static final int KEY_WIDTH = 150;

    public static VantaUiNode build(MenuHost host, ModEntry entry) {
        VantaUiNode scroll = VantaUiNode.column(12, 24).flex(1).scrollable();
        Font font = host.font();
        if (entry.isBuiltIn()) {
            addFeature(scroll, host, font, entry);
        } else if (entry.descriptor() != null && (!entry.descriptor().settings().isEmpty() || !entry.descriptor().features().isEmpty())) {
            addDescriptor(scroll, host, font, entry);
        } else {
            addInstalledInfo(scroll, host, font, entry);
        }
        return scroll;
    }

    static int descriptionWidth(MenuHost host, int controlWidth) {
        return Math.max(120, host.contentWidth() - controlWidth - 32 - 16 - 24);
    }

    public static VantaUiNode toggleControl(java.util.function.BooleanSupplier value, java.util.function.Consumer<Boolean> setter) {
        return VantaUiNode.toggle("", value, setter).menuStyle().height(30);
    }

    private static void addFeature(VantaUiNode page, MenuHost host, Font font, ModEntry entry) {
        Feature feature = entry.feature();
        boolean descriptions = VantaClientPreferences.get().showDescriptions;
        page.add(hero(host, font, entry, feature));
        KeyMapping mapping = FeatureKeybinds.mappingFor(feature);
        if (mapping != null) {
            page.add(MenuComponents.settingRow(font, "Keybind",
                    descriptions ? "Press this key to toggle " + feature.getName() + "." : null,
                    KeybindsPage.keyButton(host, mapping), KEY_WIDTH, descriptionWidth(host, KEY_WIDTH)));
        }

        if (feature == name.vantaclient.client.feature.ItemSizeFeature.INSTANCE) {
            page.add(MenuComponents.button(font, "Choose a size for each item", null, true,
                    () -> host.minecraft().gui.setScreen(new name.vantaclient.client.gui.ItemSizeScreen(host.screen()))));
        }

        if (feature == name.vantaclient.client.feature.ReplayFeature.INSTANCE) {
            page.add(MenuComponents.button(font, "Open replay library", null, true,
                    () -> host.minecraft().gui.setScreen(new name.vantaclient.client.gui.ReplayLibraryScreen(host.screen()))));
        }

        if (feature == name.vantaclient.client.feature.CrosshairFeature.INSTANCE) {
            page.add(MenuComponents.button(font, "Edit your crosshair", null, true,
                    () -> host.minecraft().gui.setScreen(new name.vantaclient.client.gui.CrosshairScreen(host.screen()))));
        }

        if (feature == name.vantaclient.client.feature.CustomSkyFeature.INSTANCE) {
            page.add(MenuComponents.button(font, "Choose your sky", null, true,
                    () -> host.minecraft().gui.setScreen(new name.vantaclient.client.gui.SkyScreen(host.screen()))));
        }

        FeatureDescriptor descriptor = VantaClientApi.features()
                .find(BuiltInFeatures.OWNER, BuiltInFeatures.idOf(feature));
        if (descriptor != null && !descriptor.allSettings().isEmpty()) {
            page.add(VantaUiNode.text("Settings", MenuTheme.textDim()).font(MenuTheme.FONT_MEDIUM).height(26));
            addSettingRows(page, host, font, descriptor.allSettings());
            page.add(restoreDefaults(host, font, descriptor.allSettings()));
        }
    }

    /** Header card: group-tinted icon, feature name and summary, and the on/off switch. */
    private static VantaUiNode hero(MenuHost host, Font font, ModEntry entry, Feature feature) {
        int tint = MenuTheme.hue(entry.group());
        VantaUiNode hero = VantaUiNode.stack(0).height(112);
        hero.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            boolean on = feature.isEnabled();
            MenuTheme.gradient(g, x, y, w, h, 18, MenuTheme.alpha(tint, on ? 74 : 34), MenuTheme.alpha(tint, 6));
            name.vantaclient.client.gui.nvg.Vg.light(g, x, y, w, h, 18, x + 54, y + h / 2.0f, w * 0.6f, 0,
                    MenuTheme.alpha(tint, on ? 120 : 56));
            name.vantaclient.client.gui.nvg.Vg.light(g, x, y, w, h, 18, x + 54, y, w * 0.7f, 1.25f,
                    MenuTheme.alpha(tint, 255));
            MenuTheme.outline(g, x, y, w, h, 18, MenuTheme.alpha(tint, on ? 110 : 50));
            MenuTheme.cursorLight(g, x, y, w, h, 18, st.mouseX(), st.mouseY(), tint);
        }));
        VantaUiNode row = VantaUiNode.row(18, 22).height(112).align(VantaUiNode.Alignment.CENTER);
        row.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                MenuComponents.drawModArt(g, f, entry, host.catalog().icon(entry.id()), x, y, 64))
                .width(64).height(64));
        int textWidth = Math.max(120, host.contentWidth() - 60 - TOGGLE_WIDTH - 36 - 36 - 36);
        VantaUiNode labels = VantaUiNode.column(4, 0).flex(1);
        labels.add(VantaUiNode.text(MenuTheme.fit(font, feature.getDescription(), textWidth, MenuTheme.FONT_MEDIUM),
                MenuTheme.ink()).font(MenuTheme.FONT_MEDIUM).height(22));
        labels.add(VantaUiNode.text(entry.group().label(), MenuTheme.lift(tint, 0.45f)).font(MenuTheme.FONT_SMALL).height(16));
        row.add(labels);
        row.add(toggleControl(feature::isEnabled, enabled -> {
            if (feature.isEnabled() != enabled) feature.toggle();
            feature.saveConfig();
            DropperUtilsConfig.save();
        }).width(TOGGLE_WIDTH));
        hero.add(row);
        return hero;
    }

    // ---- settings contributed through the Vanta API ------------------------------------------

    private static void addDescriptor(VantaUiNode page, MenuHost host, Font font, ModEntry entry) {
        boolean descriptions = VantaClientPreferences.get().showDescriptions;
        List<SettingDefinition<?>> all = new java.util.ArrayList<>(entry.descriptor().settings());
        addSettingRows(page, host, font, entry.descriptor().settings());
        for (FeatureDescriptor feature : entry.descriptor().features()) {
            if (!feature.isAvailable()) continue;
            page.add(VantaUiNode.text(feature.name(), MenuTheme.ink()).font(MenuTheme.FONT_MEDIUM).height(22));
            if (feature.hasToggle()) {
                page.add(MenuComponents.settingRow(font, "Enabled",
                        descriptions && !feature.description().isBlank() ? feature.description() : null,
                        toggleControl(feature::isEnabled, feature::setEnabled),
                        TOGGLE_WIDTH, descriptionWidth(host, TOGGLE_WIDTH)));
            }
            addSettingRows(page, host, font, feature.allSettings());
            addComponents(page, host, feature);
            all.addAll(feature.allSettings());
        }
        if (!all.isEmpty()) page.add(restoreDefaults(host, font, all));
    }

    private static void addComponents(VantaUiNode page, MenuHost host, FeatureDescriptor feature) {
        for (String componentId : feature.components()) {
            VantaUiNode node;
            try {
                node = name.vantaclient.api.ui.FeatureComponents.create(feature.ownerModId(), componentId,
                        new name.vantaclient.api.ui.FeatureComponents.Context(host.contentWidth(), host::rebuild));
                if (node == null) node = notice("No component registered for \"" + componentId + "\".");
            } catch (RuntimeException | LinkageError failure) {
                node = notice("Component \"" + componentId + "\" failed to load.");
            }
            page.add(node);
        }
    }

    private static VantaUiNode notice(String message) {
        return VantaUiNode.text(message, MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(20);
    }

    private static VantaUiNode restoreDefaults(MenuHost host, Font font, List<SettingDefinition<?>> settings) {
        return MenuComponents.button(font, "Restore defaults", Icon.RESET, false, () -> {
            for (SettingDefinition<?> setting : settings) writeValue(setting, setting.defaultValue());
            host.rebuild();
        });
    }

    /** Renders one row per visible setting; advanced settings follow the regular ones. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static void addSettingRows(VantaUiNode page, MenuHost host, Font font, List<SettingDefinition<?>> settings) {
        boolean descriptions = VantaClientPreferences.get().showDescriptions;
        boolean advancedHeader = false;
        List<SettingDefinition<?>> ordered = new java.util.ArrayList<>();
        for (SettingDefinition<?> setting : settings) if (!setting.isAdvanced()) ordered.add(setting);
        for (SettingDefinition<?> setting : settings) if (setting.isAdvanced()) ordered.add(setting);
        for (SettingDefinition setting : ordered) {
            if (!setting.isVisible()) continue;
            if (setting.isAdvanced() && !advancedHeader) {
                advancedHeader = true;
                page.add(VantaUiNode.text("Advanced", MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(20));
            }
            String description = descriptions && !setting.description().isBlank() ? setting.description() : null;
            String unit = setting.unit() == null ? "" : setting.unit().trim();
            String label = unit.isEmpty() ? setting.name() : setting.name() + " (" + unit + ")";
            VantaUiNode control = null;
            int controlWidth = TOGGLE_WIDTH;
            switch (setting.type()) {
                case BOOLEAN -> control = toggleControl(() -> Boolean.TRUE.equals(readValue(setting)),
                        value -> writeValue(setting, value));
                case INTEGER, DECIMAL -> {
                    double minimum = setting.minimum() == null ? 0.0 : setting.minimum();
                    double maximum = setting.maximum() == null ? minimum : setting.maximum();
                    double step = setting.type() == SettingDefinition.Type.INTEGER
                            ? 1.0 : Math.max(0.01, (maximum - minimum) / 100.0);
                    controlWidth = SLIDER_WIDTH;
                    control = VantaUiNode.slider("", minimum, maximum, step, () -> {
                        Object value = readValue(setting);
                        return value instanceof Number number ? number.doubleValue() : minimum;
                    }, value -> {
                        if (setting.type() == SettingDefinition.Type.INTEGER) {
                            writeValue(setting, Integer.valueOf((int) Math.round(value)));
                        } else {
                            writeValue(setting, Double.valueOf(value));
                        }
                    }).menuStyle().height(30);
                }
                case CHOICE -> {
                    controlWidth = DROPDOWN_WIDTH;
                    control = VantaUiNode.dropdown("", setting.options(), () -> {
                        Object value = readValue(setting);
                        return value instanceof String string ? string : (String) setting.options().get(0);
                    }, value -> writeValue(setting, value)).menuStyle().height(30);
                }
                case ENUM -> {
                    List<String> options = setting.options();
                    if (!options.isEmpty()) {
                        controlWidth = DROPDOWN_WIDTH;
                        control = VantaUiNode.dropdown("", options, () -> {
                            Object value = readValue(setting);
                            return value instanceof Enum<?> enumeration ? enumeration.name() : options.get(0);
                        }, value -> {
                            Object[] constants = setting.valueClass().getEnumConstants();
                            if (constants == null) return;
                            Arrays.stream(constants)
                                    .filter(option -> ((Enum<?>) option).name().equals(value))
                                    .findFirst().ifPresent(option -> writeValue(setting, option));
                        }).menuStyle().height(30);
                    }
                }
                case STRING -> {
                    int maximumLength = setting.maximum() == null ? 128
                            : Math.max(1, (int) Math.floor(setting.maximum()));
                    controlWidth = DROPDOWN_WIDTH;
                    VantaUiNode box = VantaUiNode.row(0, 0).height(30).background(MenuTheme.field())
                            .radius(8).border(MenuTheme.t(0x33FFFFFF));
                    box.add(VantaUiNode.textField(setting.name(), () -> {
                        Object value = readValue(setting);
                        return value instanceof String string ? string : "";
                    }, value -> writeValue(setting, value), maximumLength).menuStyle().flex(1));
                    control = box;
                }
            }
            if (control == null) continue;
            page.add(MenuComponents.settingRow(font, label, description, control,
                    controlWidth, descriptionWidth(host, controlWidth)));
        }
    }

    private static Object readValue(SettingDefinition<?> setting) {
        try {
            return setting.value();
        } catch (RuntimeException exception) {
            return setting.defaultValue();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void writeValue(SettingDefinition setting, Object value) {
        try {
            setting.set(value);
        } catch (RuntimeException exception) {
            System.err.println("[Vanta Client] Could not update integration setting "
                    + setting.id() + ": " + exception.getMessage());
        }
    }

    // ---- installed mods without settings Vanta can edit --------------------------------------

    private static void addInstalledInfo(VantaUiNode page, MenuHost host, Font font, ModEntry entry) {
        int plain = descriptionWidth(host, 160);
        page.add(MenuComponents.settingRow(font, "Mod ID", entry.id(),
                VantaUiNode.spacer(1), 1, plain));
        if (!entry.version().isBlank()) {
            page.add(MenuComponents.settingRow(font, "Version", entry.version(),
                    VantaUiNode.spacer(1), 1, plain));
        }
        if (entry.hasOwnConfigScreen()) {
            page.add(MenuComponents.settingRow(font, "Settings",
                    "This mod has its own settings screen.",
                    MenuComponents.button(font, "Open", Icon.ARROW_RIGHT, true, () -> {
                        Screen screen = ModConfigDiscovery.open(entry.configFactory(), host.screen());
                        if (screen != null) host.minecraft().gui.setScreen(screen);
                        else VantaNotificationManager.warning("Settings unavailable",
                                entry.name() + " did not provide a settings screen.");
                    }), 110, plain));
        } else {
            page.add(MenuComponents.settingRow(font, "Settings",
                    "Vanta cannot edit this mod's options. Configure it with the mod's own config file.",
                    VantaUiNode.spacer(1), 1, plain));
        }
    }
}
