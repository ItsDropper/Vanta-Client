package name.vantaclient.client.gui.menu;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.menu.MenuIcons.Icon;
import net.minecraft.client.gui.Font;

import java.util.Locale;

/** Accent themes with live previews plus the general appearance options. */
public final class ThemesPage {
    private ThemesPage() {}

    public static VantaUiNode build(MenuHost host) {
        Font font = host.font();
        VantaClientPreferences preferences = VantaClientPreferences.get();
        VantaUiNode scroll = VantaUiNode.column(12, 24).flex(1).scrollable();

        scroll.add(MenuComponents.sectionTitle("APPEARANCE"));
        scroll.add(MenuComponents.settingRow(font, "Light mode", "Use a light menu instead of the dark one.",
                ModSettingsPage.toggleControl(() -> preferences.lightMode, value -> {
                    preferences.lightMode = value;
                    VantaClientPreferences.save();
                    host.rebuild();
                }), ModSettingsPage.TOGGLE_WIDTH, ModSettingsPage.descriptionWidth(host, ModSettingsPage.TOGGLE_WIDTH)));

        scroll.add(MenuComponents.sectionTitle("THEMES"));
        VantaClientPreferences.Accent[] accents = VantaClientPreferences.Accent.values();
        int columns = ModsPage.columnsFor(host.contentWidth());
        for (int start = 0; start < accents.length; start += columns) {
            VantaUiNode row = VantaUiNode.row(16, 0).height(166);
            int end = Math.min(accents.length, start + columns);
            for (int index = start; index < end; index++) {
                row.add(themeCard(host, accents[index]).flex(1));
            }
            for (int fill = end - start; fill < columns; fill++) row.add(VantaUiNode.spacer(1).flex(1));
            scroll.add(row);
        }

        scroll.add(MenuComponents.sectionTitle("GENERAL"));
        int toggleDesc = ModSettingsPage.descriptionWidth(host, ModSettingsPage.TOGGLE_WIDTH);
        int sliderDesc = ModSettingsPage.descriptionWidth(host, ModSettingsPage.SLIDER_WIDTH);
        scroll.add(MenuComponents.settingRow(font, "Animations", "Menu motion, lobby camera and interface transitions.",
                ModSettingsPage.toggleControl(() -> preferences.animations, value -> {
                    preferences.animations = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Interface sounds", "Soft clicks and toggle sounds in the menus.",
                ModSettingsPage.toggleControl(() -> preferences.uiSounds, value -> {
                    preferences.uiSounds = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Lobby ambience", "Quiet wind and birdsong on the title screen. Follows the ambient volume.",
                ModSettingsPage.toggleControl(() -> preferences.lobbyAmbience, value -> {
                    preferences.lobbyAmbience = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Lobby readout", "Clock, frame rate and memory in the corner of the title screen.",
                ModSettingsPage.toggleControl(() -> preferences.lobbyStats, value -> {
                    preferences.lobbyStats = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Vanta server list", "Use Vanta's multiplayer screen instead of the vanilla one.",
                ModSettingsPage.toggleControl(() -> preferences.vantaServerList, value -> {
                    preferences.vantaServerList = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Background blur", "Blur the game behind Vanta menus.",
                ModSettingsPage.toggleControl(() -> preferences.menuBlur, value -> {
                    preferences.menuBlur = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Blur strength", "How strong the background blur is.",
                VantaUiNode.slider("", 0, 10, 1, () -> (double) preferences.menuBlurStrength, value -> {
                    preferences.menuBlurStrength = (int) Math.round(value);
                    VantaClientPreferences.save();
                }).menuStyle().height(30), ModSettingsPage.SLIDER_WIDTH, sliderDesc));
        scroll.add(MenuComponents.settingRow(font, "Vanta world list", "Use Vanta's world list instead of the vanilla one.",
                ModSettingsPage.toggleControl(() -> preferences.vantaWorldList, value -> {
                    preferences.vantaWorldList = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Lobby pose", "How your character stands in the lobby.",
                VantaUiNode.dropdown("", java.util.List.of("Standing", "Crouching"), () -> preferences.lobbyPose,
                        value -> {
                            preferences.lobbyPose = value;
                            VantaClientPreferences.save();
                        }).menuStyle().height(32), 150, sliderDesc));
        scroll.add(MenuComponents.settingRow(font, "Lobby time", "Time of day in the title screen world. Auto follows your clock.",
                VantaUiNode.dropdown("", java.util.List.of("Auto", "Morning", "Noon", "Sunset", "Night"),
                        () -> preferences.lobbyTime, value -> {
                            preferences.lobbyTime = value;
                            VantaClientPreferences.save();
                        }).menuStyle().height(32), 150, sliderDesc));
        scroll.add(MenuComponents.settingRow(font, "Vanta option screens", "Use Vanta's sound, chat, mouse, skin, accessibility and video screens.",
                ModSettingsPage.toggleControl(() -> preferences.vantaOptionScreens, value -> {
                    preferences.vantaOptionScreens = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Vanta statistics", "Use Vanta's statistics screen instead of the vanilla one.",
                ModSettingsPage.toggleControl(() -> preferences.vantaStatsScreen, value -> {
                    preferences.vantaStatsScreen = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Vanta buttons", "Restyle buttons on vanilla screens such as Options.",
                ModSettingsPage.toggleControl(() -> preferences.vantaWidgets, value -> {
                    preferences.vantaWidgets = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Vanta name icon", "Show the Vanta icon before names of Vanta users, in name tags and the tab list.",
                ModSettingsPage.toggleControl(() -> preferences.showVantaTagIcons, value -> {
                    preferences.showVantaTagIcons = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Share my icon", "Let other Vanta users see the icon on your name. Needs a presence service address.",
                ModSettingsPage.toggleControl(() -> preferences.shareVantaPresence, value -> {
                    preferences.shareVantaPresence = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Lobby behind menus", "Keep the lobby scene behind Options and other vanilla menus.",
                ModSettingsPage.toggleControl(() -> preferences.lobbyBehindMenus, value -> {
                    preferences.lobbyBehindMenus = value;
                    VantaClientPreferences.save();
                }), ModSettingsPage.TOGGLE_WIDTH, toggleDesc));
        scroll.add(MenuComponents.settingRow(font, "Panel opacity", "How see-through the menu panel is.",
                VantaUiNode.slider("", 0.72, 0.98, 0.02, () -> preferences.panelOpacity, value -> {
                    preferences.panelOpacity = value;
                    VantaClientPreferences.save();
                }).menuStyle().height(30), ModSettingsPage.SLIDER_WIDTH, sliderDesc));
        scroll.add(MenuComponents.settingRow(font, "Interface scale", "Size of the Vanta menu and HUD editor.",
                VantaUiNode.slider("", 0.5, 1.2, 0.05, () -> preferences.uiScale, value -> {
                    preferences.uiScale = value;
                    VantaClientPreferences.save();
                }).menuStyle().height(30), ModSettingsPage.SLIDER_WIDTH, sliderDesc));
        return scroll;
    }

    private static VantaUiNode themeCard(MenuHost host, VantaClientPreferences.Accent accent) {
        String name = accent.name().charAt(0) + accent.name().substring(1).toLowerCase(Locale.ROOT);
        return VantaUiNode.canvas((g, font, x, y, w, h, st) -> {
            boolean selected = VantaClientPreferences.get().accent == accent;
            int color = accent.color();
            MenuTheme.fill(g, x, y, w, h, 14, st.hovered() ? MenuTheme.cardHover() : MenuTheme.card());
            MenuTheme.outline(g, x, y, w, h, 14, selected ? color : st.hovered() ? MenuTheme.t(0x47FFFFFF) : MenuTheme.t(0x26FFFFFF));
            if (selected) MenuTheme.outline(g, x + 1, y + 1, w - 2, h - 2, 13, MenuTheme.alpha(color, 120));

            // Miniature of the menu using this accent.
            int px = x + 14;
            int py = y + 14;
            int pw = w - 28;
            int ph = h - 14 - 14 - 34;
            MenuTheme.fill(g, px, py, pw, ph, 9, MenuTheme.t(0xFF0C0E12));
            MenuTheme.outline(g, px, py, pw, ph, 9, MenuTheme.t(0xFF22252C));
            MenuTheme.fill(g, px + 8, py + 8, 18, 5, 2, MenuTheme.t(0x30FFFFFF));
            for (int i = 0; i < 3; i++) {
                MenuTheme.fill(g, px + 8, py + 20 + i * 11, 22, 7, 3, i == 0 ? MenuTheme.alpha(color, 90) : MenuTheme.t(0xFF1B1E25));
            }
            int gx = px + 40;
            int gw = Math.max(10, (pw - 40 - 8 - 6) / 2);
            for (int i = 0; i < 2; i++) {
                int cx = gx + i * (gw + 6);
                MenuTheme.fill(g, cx, py + 8, gw, ph - 16, 5, MenuTheme.t(0xFF16181D));
                MenuTheme.fill(g, cx + 4, py + ph - 8 - 11, gw - 8, 7, 3, color);
            }
            MenuTheme.text(g, font, name, x + 14, y + h - 14 - 10, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            if (selected) {
                MenuIcons.draw(g, Icon.CHECK, x + w - 14 - 18, y + h - 14 - 18, 18, color);
            }
            if (st.focused()) MenuTheme.outline(g, x - 1, y - 1, w + 2, h + 2, 15, MenuTheme.accent());
        }).height(166).tooltip("Use " + name.toLowerCase(Locale.ROOT) + " as the interface accent").onClick(() -> {
            VantaClientPreferences.get().accent = accent;
            VantaClientPreferences.save();
            host.rebuild();
        });
    }
}
