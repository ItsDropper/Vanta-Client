package name.vantaclient.client.gui;

import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.compose.components.VantaComponents;
import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.framework.VantaUiRuntime;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.List;

/** Retained-mode settings surface for settings contributed through the Vanta API. */
public final class VantaIntegrationSettingsScreen extends Screen implements VantaCompose.Screen {
    private final Screen parent;
    private final ModDescriptor descriptor;
    private VantaUiRuntime runtime;

    public VantaIntegrationSettingsScreen(Screen parent, ModDescriptor descriptor) {
        super(Component.literal(descriptor.displayName()));
        this.parent = parent;
        this.descriptor = descriptor;
    }

    @Override
    protected void init() {
        rebuildUi();
    }

    private void rebuildUi() {
        if (runtime != null) runtime.dispose();
        runtime = new VantaUiRuntime(buildRoot());
        runtime.setScale((float) name.vantaclient.client.config.VantaClientPreferences.get().uiScale);
        runtime.layout(font, width, height);
    }

    private VantaUiNode buildRoot() {
        boolean compact = width < 700;
        VantaUiNode root = VantaUiNode.column(10, 12);
        VantaUiNode header = VantaUiNode.row(10, 12).height(46)
                .background(VantaUiTheme.PANEL).align(VantaUiNode.Alignment.CENTER);
        header.add(VantaUiNode.icon(VantaUiNode.Icon.OVERVIEW));
        VantaUiNode heading = VantaComponents.sectionHeader(
                "VANTA INTEGRATION", descriptor.displayName(), null).flex(1);
        header.add(heading);
        header.add(VantaComponents.actionButton("BACK", null,
                VantaComponents.ButtonVariant.SECONDARY, this::onClose).height(30));
        root.add(header);

        VantaUiNode content = VantaComponents.panel(VantaComponents.Surface.PANEL,
                12, compact ? 12 : 18).flex(1).scrollable();
        content.add(VantaUiNode.eyebrow(descriptor.id()
                + (descriptor.version().isBlank() ? "" : " / " + descriptor.version())));
        if (!descriptor.description().isBlank()) {
            content.add(VantaUiNode.paragraph(descriptor.description(),
                    VantaUiTheme.TEXT_SECONDARY, 3));
        }
        java.util.List<SettingDefinition<?>> allSettings = new java.util.ArrayList<>(descriptor.settings());
        descriptor.features().forEach(feature -> allSettings.addAll(feature.allSettings()));
        if (allSettings.isEmpty()) {
            content.add(VantaUiNode.text("This integration does not expose configurable settings.",
                    VantaUiTheme.TEXT_MUTED));
        } else {
            VantaUiNode settings = VantaComponents.panel(VantaComponents.Surface.ELEVATED, 9, 12);
            for (SettingDefinition<?> definition : allSettings) {
                addSetting(settings, definition);
            }
            content.add(settings);
        }
        root.add(content);
        return root;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void addSetting(VantaUiNode panel, SettingDefinition setting) {
        String description = setting.description();
        VantaUiNode control = null;
        switch (setting.type()) {
            case BOOLEAN -> control = VantaUiNode.toggle(setting.name(),
                    () -> Boolean.TRUE.equals(readValue(setting)),
                    value -> writeValue(setting, value));
            case INTEGER, DECIMAL -> {
                double minimum = setting.minimum() == null ? 0.0 : setting.minimum();
                double maximum = setting.maximum() == null ? minimum : setting.maximum();
                double step = setting.type() == SettingDefinition.Type.INTEGER
                        ? 1.0 : Math.max(0.01, (maximum - minimum) / 100.0);
                control = VantaUiNode.slider(setting.name(), minimum, maximum, step,
                        () -> {
                            Object value = readValue(setting);
                            return value instanceof Number number ? number.doubleValue() : minimum;
                        }, value -> {
                            if (setting.type() == SettingDefinition.Type.INTEGER) {
                                writeValue(setting, Integer.valueOf((int) Math.round(value)));
                            } else {
                                writeValue(setting, Double.valueOf(value));
                            }
                        });
            }
            case ENUM -> {
                List<String> options = setting.options();
                if (options.isEmpty()) {
                    control = VantaUiNode.text(setting.name() + " — no available options",
                            VantaUiTheme.TEXT_MUTED);
                } else {
                    control = VantaUiNode.dropdown(setting.name(), options,
                            () -> {
                                Object value = readValue(setting);
                                return value instanceof Enum<?> enumeration
                                        ? enumeration.name() : options.get(0);
                            }, value -> {
                                Object[] constants = setting.valueClass().getEnumConstants();
                                if (constants == null) return;
                                Arrays.stream(constants)
                                        .filter(option -> ((Enum<?>) option).name().equals(value))
                                        .findFirst().ifPresent(option -> writeValue(setting, option));
                            });
                }
            }
            case CHOICE -> control = VantaUiNode.dropdown(setting.name(), setting.options(),
                    () -> {
                        Object value = readValue(setting);
                        return value instanceof String string ? string : (String) setting.options().get(0);
                    }, value -> writeValue(setting, value));
            case STRING -> {
                int maximumLength = setting.maximum() == null ? 128
                        : Math.max(1, (int) Math.floor(setting.maximum()));
                control = VantaUiNode.textField(setting.name(),
                        () -> {
                            Object value = readValue(setting);
                            return value instanceof String string ? string : "";
                        }, value -> writeValue(setting, value), maximumLength);
            }
        }

        if (control != null) {
            VantaUiNode actions = VantaUiNode.row(8, 0).align(VantaUiNode.Alignment.CENTER);
            actions.add(control.flex(1));
            if (setting.type() != SettingDefinition.Type.ENUM
                    || !setting.options().isEmpty()) {
                actions.add(VantaComponents.actionButton("Reset", VantaUiNode.Icon.RESET,
                        VantaComponents.ButtonVariant.QUIET,
                        () -> writeValue(setting, setting.defaultValue())).size(76, 28)
                        .tooltip("Restore the default value"));
            }
            panel.add(VantaComponents.settingRow(setting.name(), description, actions, 0));
        } else if (description != null && !description.isBlank()) {
            panel.add(VantaComponents.sectionHeader(null, setting.name(), description));
        }
        panel.add(VantaComponents.divider());
    }

    private Object readValue(SettingDefinition<?> setting) {
        try {
            return setting.value();
        } catch (RuntimeException exception) {
            return setting.defaultValue();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void writeValue(SettingDefinition setting, Object value) {
        try {
            setting.set(value);
        } catch (RuntimeException exception) {
            System.err.println("[Vanta Client] Could not update integration setting "
                    + setting.id() + ": " + exception.getMessage());
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (runtime != null) runtime.tick();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        VantaCompose.renderScrim(graphics, width, height);
        if (runtime != null) {
            runtime.setScale((float) name.vantaclient.client.config.VantaClientPreferences.get().uiScale);
            runtime.render(graphics, font, width, height, mouseX, mouseY);
        }
        super.extractRenderState(graphics);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (runtime != null && runtime.mouseClicked(event.x(), event.y(), event.button(), font)) return true;
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean handled = runtime != null && runtime.mouseReleased(event.button());
        return handled || super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (runtime != null && runtime.mouseDragged(event.x(), event.y(), event.button())) return true;
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (runtime != null && runtime.mouseScrolled(mouseX, mouseY, scrollY)) return true;
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean shiftDown = (event.modifiers() & 1) != 0;
        if (runtime != null && runtime.keyPressed(event.key(), shiftDown)) return true;
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (runtime != null && runtime.charTyped(event.codepoint())) return true;
        return super.charTyped(event);
    }

    @Override
    public void removed() {
        if (runtime != null) runtime.dispose();
        super.removed();
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(parent);
        else super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
