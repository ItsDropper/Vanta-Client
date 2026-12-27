package name.vantaclient.client.gui.menu;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.menu.MenuIcons.Icon;
import name.vantaclient.client.integration.ModConfigDiscovery;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The Mods page: filter chips, grid/list toggle and one tile per feature or installed mod. */
public final class ModsPage {
    private ModsPage() {}

    /** Filter selection that survives page rebuilds. */
    public static final class State {
        private ModEntry.Group group;
        private boolean favoritesOnly;
        private boolean enabledOnly;

        public void reset() {
            group = null;
            favoritesOnly = false;
            enabledOnly = false;
        }

        public void selectGroup(ModEntry.Group value) {
            group = value;
            favoritesOnly = false;
            enabledOnly = false;
        }
    }

    /** Number of card columns for a page body of the given width. */
    public static int columnsFor(int contentWidth) {
        if (contentWidth >= 760) return 4;
        if (contentWidth >= 520) return 3;
        return 2;
    }

    public static VantaUiNode build(MenuHost host) {
        State state = host.modsState();
        VantaClientPreferences preferences = VantaClientPreferences.get();
        Set<String> favorites = preferences.favoriteMods;
        ModCatalog catalog = host.catalog();
        Font font = host.font();

        VantaUiNode page = VantaUiNode.column(0, 0).flex(1);
        addFilterRows(page, host, state, preferences);

        String query = host.search();
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        List<ModEntry> visible = new ArrayList<>();
        for (ModEntry entry : catalog.entries()) {
            boolean inFilter = state.favoritesOnly
                    ? favorites.contains(entry.id())
                    : state.enabledOnly ? entry.isBuiltIn() && entry.feature().isEnabled()
                    : state.group == null || entry.group() == state.group;
            if (inFilter && entry.matchesNormalized(normalizedQuery)) visible.add(entry);
        }

        VantaUiNode scroll = VantaUiNode.column(16, 24).flex(1).scrollable();
        if (visible.isEmpty()) {
            scroll.add(VantaUiNode.spacer(40));
            String message = state.favoritesOnly && host.search().isBlank()
                    ? "No favorites yet. Open a mod and use the star to pin it here."
                    : state.enabledOnly && host.search().isBlank()
                    ? "Nothing is on yet. Flip the switch on any mod."
                    : catalog.isScanning() ? "Scanning your mods folder…" : "No mods match your filters.";
            scroll.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> MenuTheme.textCentered(g, f, message,
                    x + w / 2, y + h / 2, MenuTheme.textMuted(), MenuTheme.FONT_UI)).height(30));
            page.add(scroll);
            return page;
        }

        scroll.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            int on = 0;
            for (ModEntry entry : visible) if (entry.isBuiltIn() && entry.feature().isEnabled()) on++;
            String summary = visible.size() + (visible.size() == 1 ? " mod" : " mods")
                    + (on > 0 ? "  ·  " + on + " enabled" : "");
            MenuTheme.text(g, f, summary, x + 2, y + h / 2, MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
        }).height(18));

        if (preferences.modsListView) {
            for (ModEntry entry : visible) {
                scroll.add(MenuComponents.modRow(entry, () -> catalog.icon(entry.id()),
                        () -> favorites.contains(entry.id()), () -> open(host, entry), visible.indexOf(entry)));
            }
        } else {
            int columns = columnsFor(host.contentWidth());
            for (int start = 0; start < visible.size(); start += columns) {
                VantaUiNode row = VantaUiNode.row(16, 0).height(150);
                int end = Math.min(visible.size(), start + columns);
                for (int index = start; index < end; index++) {
                    ModEntry entry = visible.get(index);
                    row.add(MenuComponents.modCard(entry, () -> catalog.icon(entry.id()),
                            () -> favorites.contains(entry.id()), () -> open(host, entry), index).flex(1));
                }
                for (int fill = end - start; fill < columns; fill++) {
                    row.add(VantaUiNode.spacer(1).flex(1));
                }
                scroll.add(row);
            }
        }
        page.add(scroll);
        return page;
    }

    private static void addFilterRows(VantaUiNode page, MenuHost host, State state,
                                      VantaClientPreferences preferences) {
        Font font = host.font();
        // The last line also holds the grid/list button.
        int available = Math.max(200, host.contentWidth() - 48 - 42);
        // Every chip but Favorites loses its icon when the full set would spill onto a second line.
        int needed = MenuComponents.chipWidth(font, Icon.ALL, "All")
                + MenuComponents.chipWidth(font, Icon.CHECK, "Enabled")
                + MenuComponents.chipWidth(font, Icon.STAR, "Favorites") + 3 * 8;
        for (ModEntry.Group group : ModEntry.Group.values()) {
            needed += MenuComponents.chipWidth(font, groupIcon(group), group.label()) + 8;
        }
        boolean slim = needed > available;

        List<VantaUiNode> chips = new ArrayList<>();
        List<Integer> widths = new ArrayList<>();
        addChip(chips, widths, font, slim ? null : Icon.ALL, "All",
                state.group == null && !state.favoritesOnly && !state.enabledOnly, () -> {
                    state.reset();
                    host.rebuild();
                });
        addChip(chips, widths, font, slim ? null : Icon.CHECK, "Enabled", state.enabledOnly, () -> {
            state.reset();
            state.enabledOnly = true;
            MenuComponents.replayIntro();
            host.rebuild();
        });
        addChip(chips, widths, font, Icon.STAR, "Favorites", state.favoritesOnly, () -> {
            state.reset();
            state.favoritesOnly = true;
            MenuComponents.replayIntro();
            host.rebuild();
        });
        for (ModEntry.Group group : ModEntry.Group.values()) {
            addChip(chips, widths, font, slim ? null : groupIcon(group), group.label(), state.group == group, () -> {
                state.selectGroup(group);
                MenuComponents.replayIntro();
                host.rebuild();
            });
        }

        List<VantaUiNode> line = new ArrayList<>();
        int used = 0;
        boolean first = true;
        for (int chipIndex = 0; chipIndex < chips.size(); chipIndex++) {
            VantaUiNode chip = chips.get(chipIndex);
            int chipWidth = widths.get(chipIndex);
            if (!line.isEmpty() && used + chipWidth + 8 > available) {
                page.add(chipRow(line, host, preferences, first, false));
                first = false;
                line = new ArrayList<>();
                used = 0;
            }
            line.add(chip);
            used += chipWidth + 8;
        }
        page.add(chipRow(line, host, preferences, first, true));
    }

    private static Icon groupIcon(ModEntry.Group group) {
        return group == ModEntry.Group.OTHER ? Icon.DOTS : MenuComponents.iconFor(group);
    }

    private static void addChip(List<VantaUiNode> chips, List<Integer> widths, Font font, Icon icon,
                                String label, boolean selected, Runnable action) {
        widths.add(MenuComponents.chipWidth(font, icon, label));
        chips.add(MenuComponents.chip(font, icon, label, selected, action));
    }

    private static VantaUiNode chipRow(List<VantaUiNode> chips, MenuHost host,
                                       VantaClientPreferences preferences, boolean first, boolean last) {
        VantaUiNode row = VantaUiNode.row(8, 0).height(42).align(VantaUiNode.Alignment.CENTER);
        row.add(VantaUiNode.spacer(1).width(16));
        for (VantaUiNode chip : chips) row.add(chip);
        row.add(VantaUiNode.spacer(1).flex(1));
        if (last) {
            if (host.catalog().isScanning()) {
                row.add(VantaUiNode.text("Scanning…", MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).width(70));
            }
            boolean list = preferences.modsListView;
            row.add(MenuComponents.iconButton(list ? Icon.GRID : Icon.LIST,
                    list ? "Grid view" : "List view", true, () -> {
                        preferences.modsListView = !preferences.modsListView;
                        VantaClientPreferences.save();
                        host.rebuild();
                    }));
        }
        row.add(VantaUiNode.spacer(1).width(16));
        return row;
    }

    /** Opens a mod's settings page, or the mod's own config screen when it has no Vanta settings. */
    static void open(MenuHost host, ModEntry entry) {
        if (!entry.configurableInVanta() && entry.hasOwnConfigScreen()) {
            Screen screen = ModConfigDiscovery.open(entry.configFactory(), host.screen());
            if (screen != null) {
                host.minecraft().gui.setScreen(screen);
                return;
            }
            VantaNotificationManager.warning("Settings unavailable",
                    entry.name() + " did not provide a settings screen.");
        }
        host.navigate(new MenuHost.Route(MenuHost.Page.MOD, entry.id()));
    }
}
