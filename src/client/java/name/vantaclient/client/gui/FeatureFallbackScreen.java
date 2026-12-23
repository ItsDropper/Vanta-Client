package name.vantaclient.client.gui;

import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.feature.FeatureDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Plain Minecraft screen generated from the same feature registry as the Vanta menu. It uses only
 * vanilla widgets, so it keeps working when the Vanta UI is disabled or fails to build.
 */
public final class FeatureFallbackScreen extends Screen {
    private static final int ROW_WIDTH = 300;
    private static final int ROW_HEIGHT = 20;
    private static final int ROW_STEP = 24;

    private record Entry(String label, Supplier<String> value, Runnable action) {}

    private final Screen parent;
    private int page;

    public FeatureFallbackScreen(Screen parent) {
        super(Component.literal("Vanta Client features"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        List<Entry> entries = entries();
        int perPage = Math.max(1, (height - 80) / ROW_STEP);
        int pages = Math.max(1, (entries.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        int left = (width - ROW_WIDTH) / 2;
        int y = 32;
        for (int i = page * perPage; i < Math.min(entries.size(), (page + 1) * perPage); i++) {
            Entry entry = entries.get(i);
            Button button = Button.builder(Component.literal(text(entry)), pressed -> {
                try {
                    entry.action().run();
                } catch (RuntimeException failure) {
                    System.err.println("[Vanta Client] Fallback setting change failed: " + failure.getMessage());
                }
                rebuildWidgets();
            }).bounds(left, y, ROW_WIDTH, ROW_HEIGHT).build();
            button.active = entry.action() != null;
            addRenderableWidget(button);
            y += ROW_STEP;
        }
        int bottom = height - 28;
        Button previous = Button.builder(Component.literal("Previous"), pressed -> {
            page--;
            rebuildWidgets();
        }).bounds(left, bottom, 90, ROW_HEIGHT).build();
        previous.active = page > 0;
        addRenderableWidget(previous);
        addRenderableWidget(Button.builder(Component.literal("Done"), pressed -> onClose())
                .bounds(left + 100, bottom, 100, ROW_HEIGHT).build());
        Button next = Button.builder(Component.literal("Next"), pressed -> {
            page++;
            rebuildWidgets();
        }).bounds(left + 210, bottom, 90, ROW_HEIGHT).build();
        next.active = page < pages - 1;
        addRenderableWidget(next);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        super.extractRenderState(graphics);
        String title = getTitle().getString();
        graphics.text(font, title, (width - font.width(title)) / 2, 14, 0xFFFFFFFF, true);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private static String text(Entry entry) {
        String value = entry.value() == null ? "" : entry.value().get();
        return value.isEmpty() ? entry.label() : entry.label() + ": " + value;
    }

    private static List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        for (FeatureDescriptor feature : VantaClientApi.features().snapshot()) {
            if (!feature.isAvailable()) continue;
            entries.add(new Entry("-- " + feature.name() + " --", null, null));
            if (feature.hasToggle()) {
                entries.add(new Entry("Enabled", () -> feature.isEnabled() ? "On" : "Off",
                        () -> feature.setEnabled(!feature.isEnabled())));
            }
            for (SettingDefinition<?> setting : feature.allSettings()) {
                if (!setting.isVisible()) continue;
                entries.add(new Entry(setting.name(), () -> display(setting),
                        setting.type() == SettingDefinition.Type.STRING ? null : () -> cycle(setting)));
            }
        }
        return entries;
    }

    private static String display(SettingDefinition<?> setting) {
        Object value = setting.value();
        String unit = setting.unit() == null ? "" : setting.unit();
        if (value instanceof Boolean flag) return flag ? "On" : "Off";
        if (value instanceof Double number) return String.format(java.util.Locale.ROOT, "%.2f", number) + unit;
        if (value instanceof Enum<?> constant) return constant.name();
        return value + unit;
    }

    /** Advances to the next value, wrapping from the maximum back to the minimum. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void cycle(SettingDefinition setting) {
        Object value = setting.value();
        switch (setting.type()) {
            case BOOLEAN -> setting.set(!Boolean.TRUE.equals(value));
            case INTEGER -> {
                int minimum = (int) Math.ceil(setting.minimum());
                int maximum = (int) Math.floor(setting.maximum());
                int step = Math.max(1, (maximum - minimum) / 20);
                int next = ((Integer) value) + step;
                setting.set(next > maximum ? minimum : next);
            }
            case DECIMAL -> {
                double minimum = setting.minimum();
                double maximum = setting.maximum();
                double step = Math.max(0.01, (maximum - minimum) / 20.0);
                double next = Math.round(((Double) value + step) * 100.0) / 100.0;
                setting.set(next > maximum ? minimum : next);
            }
            case CHOICE -> {
                List<String> options = setting.options();
                setting.set(options.get((options.indexOf(value) + 1) % options.size()));
            }
            case ENUM -> {
                Object[] constants = setting.valueClass().getEnumConstants();
                if (constants == null || constants.length == 0) return;
                int index = java.util.Arrays.asList(constants).indexOf(value);
                setting.set(constants[(index + 1) % constants.length]);
            }
            default -> { }
        }
    }
}
