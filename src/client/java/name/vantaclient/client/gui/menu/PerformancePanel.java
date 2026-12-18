package name.vantaclient.client.gui.menu;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.gui.VantaSetupScreen;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.menu.MenuIcons.Icon;
import name.vantaclient.client.util.MemoryAdvisor;
import net.minecraft.client.gui.Font;

import java.util.Locale;

/** Live memory status and advice, shown at the top of the Preferences page. */
public final class PerformancePanel {
    private PerformancePanel() {}

    public static VantaUiNode build(MenuHost host) {
        Font font = host.font();
        VantaClientPreferences preferences = VantaClientPreferences.get();
        VantaUiNode card = VantaUiNode.column(10, 18).background(MenuTheme.row())
                .border(MenuTheme.borderRest()).radius(14);

        card.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MemoryAdvisor.Advice advice = MemoryAdvisor.latestAdvice();
            int tint = tint(advice.kind());
            MenuTheme.fill(g, x, y, 40, 40, 12, MenuTheme.alpha(tint, 40));
            MenuTheme.outline(g, x, y, 40, 40, 12, MenuTheme.alpha(tint, 96));
            MenuIcons.draw(g, Icon.GAUGE, x + 10, y + 10, 20, tint);
            MenuTheme.text(g, f, MenuTheme.fit(f, MemoryAdvisor.title(advice), w - 56, MenuTheme.FONT_MEDIUM),
                    x + 54, y + 13, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            MenuTheme.text(g, f, MenuTheme.fit(f, statusLine(), w - 56, MenuTheme.FONT_SMALL), x + 54, y + 31,
                    MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
        }).height(42));

        card.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            long[] heap = MemoryAdvisor.heapNowMb();
            String left = "Memory in use";
            String right = MemoryAdvisor.formatGb(heap[0]) + " of " + MemoryAdvisor.formatGb(heap[1]);
            MenuTheme.text(g, f, left, x, y + 8, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
            MenuTheme.text(g, f, right, x + w - MenuTheme.width(f, right, MenuTheme.FONT_SMALL), y + 8,
                    MenuTheme.ink(), MenuTheme.FONT_SMALL);
            MenuTheme.fill(g, x, y + 22, w, 8, 4, MenuTheme.alpha(MenuTheme.wash(), 26));
            double used = heap[1] <= 0 ? 0 : Math.min(1.0, heap[0] / (double) heap[1]);
            int fillWidth = Math.max(8, (int) Math.round(w * used));
            MenuTheme.fill(g, x, y + 22, fillWidth, 8, 4, tint(MemoryAdvisor.latestAdvice().kind()));
        }).height(34));

        card.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MemoryAdvisor.Reading reading = MemoryAdvisor.latestReading();
            String text = reading == null
                    ? "Collecting data. A full reading is ready a minute or two after you start playing."
                    : MemoryAdvisor.message(MemoryAdvisor.latestAdvice(), reading);
            int line = 0;
            for (String part : MenuText.wrap(f, text, w, MenuTheme.FONT_UI, 2)) {
                MenuTheme.text(g, f, part, x, y + 9 + line * 20, MenuTheme.ink(), MenuTheme.FONT_UI);
                line++;
            }
        }).height(48));

        card.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            String how = "Vanta Launcher: Instance settings > Memory. Other launchers: add " + argument()
                    + " to the Java arguments.";
            int line = 0;
            for (String part : MenuText.wrap(f, how, w, MenuTheme.FONT_SMALL, 2)) {
                MenuTheme.text(g, f, part, x, y + 8 + line * 17, MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
                line++;
            }
        }).height(36));

        card.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.text(g, f, "Video preset", x, y + 8, MenuTheme.ink(), MenuTheme.FONT_UI);
            int line = 0;
            for (String part : MenuText.wrap(f, "Sets view distance, simulation distance, particles and entity shadows in one click. "
                    + "Your other video options stay as they are.", w, MenuTheme.FONT_SMALL, 2)) {
                MenuTheme.text(g, f, part, x, y + 28 + line * 17, MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
                line++;
            }
        }).height(62));
        VantaUiNode presets = VantaUiNode.row(8, 0).height(36).align(VantaUiNode.Alignment.CENTER);
        for (VantaSetupScreen.Preset preset : new VantaSetupScreen.Preset[]{
                VantaSetupScreen.Preset.PERFORMANCE, VantaSetupScreen.Preset.BALANCED, VantaSetupScreen.Preset.QUALITY}) {
            presets.add(MenuComponents.chip(font, null, preset.label(), false, () -> {
                VantaSetupScreen.applyPreset(preset, host.minecraft().options);
                long heap = MemoryAdvisor.heapNowMb()[1];
                VantaNotificationManager.success(preset.label() + " preset applied",
                        preset.summary(heap));
            }));
        }
        card.add(presets);

        VantaUiNode buttons = VantaUiNode.row(10, 0).height(40);
        buttons.add(MenuComponents.button(font, "Copy " + argument(), Icon.LIST, false, () -> {
            host.minecraft().keyboardHandler.setClipboard(argument());
            VantaNotificationManager.success("Copied", argument() + " copied to the clipboard.");
        }));
        buttons.add(MenuComponents.button(font, "Run setup again", Icon.SPARKLE, false, () ->
                host.minecraft().setScreen(new VantaSetupScreen(host.screen()))));
        card.add(buttons);

        int toggleDesc = ModSettingsPage.descriptionWidth(host, ModSettingsPage.TOGGLE_WIDTH);
        card.add(MenuComponents.settingRow(font, "Performance advice",
                "Tell me in game when Minecraft needs a different amount of memory (at most every two days) or runs at a low frame rate (at most weekly).",
                ModSettingsPage.toggleControl(() -> !preferences.memoryAdviceMuted, value -> {
                    preferences.memoryAdviceMuted = !value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        return card;
    }

    /** The JVM argument for the recommended heap, or for the current one when no change is advised. */
    static String argument() {
        MemoryAdvisor.Advice advice = MemoryAdvisor.latestAdvice();
        long megabytes = advice.recommendedHeapMb() > 0 ? advice.recommendedHeapMb() : MemoryAdvisor.heapNowMb()[1];
        long gigabytes = Math.max(1, Math.round(megabytes / 1024.0));
        return "-Xmx" + gigabytes + "G";
    }

    private static String statusLine() {
        long[] system = MemoryAdvisor.systemMemoryMb();
        long[] heap = MemoryAdvisor.heapNowMb();
        String allocation = "Minecraft can use " + MemoryAdvisor.formatGb(heap[1]);
        if (system[0] <= 0) return allocation;
        return allocation + " of this computer's " + MemoryAdvisor.formatGb(system[0])
                + String.format(Locale.ROOT, " (%s free)", MemoryAdvisor.formatGb(system[1]));
    }

    private static int tint(MemoryAdvisor.Kind kind) {
        return switch (kind) {
            case HEALTHY -> 0xFF3DD68C;
            case LOWER_HEAP -> MenuTheme.accent();
            case RAISE_HEAP, FREE_SYSTEM_MEMORY -> 0xFFF2C14E;
            case LOWER_DEMAND -> MenuTheme.DANGER;
        };
    }
}
