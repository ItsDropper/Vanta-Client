package name.vantaclient.client.gui.menu;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.feature.FeatureDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.menu.MenuIcons.Icon;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Cross-page search for Vanta features and the supported, non-combat mod integrations.
 * Third-party mods outside the supported integration set are intentionally left to their own
 * config screens rather than being indexed as arbitrary executable mod content.
 */
public final class GlobalSearchPage {
    private static final Set<String> SEARCHABLE_MODS = Set.of(
            "ambience", "sodium", "iris", "entityculling", "immediatelyfast", "zoomify",
            "betterblockentities", "betterpingdisplay", "betterhurtcam", "commandkeys", "cwb",
            "ferritecore", "fullbright", "lithium", "nvidium", "polyblur", "polydium",
            "totemtweaks", "voxy", "voxyworldgenv2", "skinlayers3d"
    );

    /** Searchable labels exposed by the mod's own settings screen. */
    private static final java.util.Map<String, List<String>> MOD_SETTING_SEARCH_TERMS = java.util.Map.of(
            "skinlayers3d", List.of(
                    "3D Hat", "3D Jacket", "3D Left Sleeve", "3D Right Sleeve",
                    "3D Left Pants", "3D Right Pants", "Level Of Detail Distance",
                    "Voxel Size", "Head Voxel Size", "Body Voxel Height",
                    "Torso Voxel Width", "3D Skulls", "3D Skull Items",
                    "Skull Voxel Size", "Fast Render", "First Person Voxel Size",
                    "Compatibility Mode", "Iris Compatibility Mode", "Sodium Workaround"
            )
    );

    private record Hit(String title, String detail, String ownerId, boolean feature) {}

    private GlobalSearchPage() {}

    public static VantaUiNode build(MenuHost host, String query, Consumer<String> changed) {
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        VantaUiNode page = VantaUiNode.column(12, 14).flex(1);

        VantaUiNode search = VantaUiNode.row(0, 0).height(44).background(MenuTheme.field())
                .radius(12).border(MenuTheme.alpha(MenuTheme.accent(), 210));
        search.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                MenuIcons.draw(g, Icon.SEARCH, x + 12, y + (h - 18) / 2, 18, MenuTheme.textDim()))
                .width(42));
        VantaUiNode field = VantaUiNode.textField("Search mods, settings and features",
                () -> query == null ? "" : query, changed, 100).menuStyle().height(42).flex(1);
        search.add(field);
        host.focusAfterBuild(field);
        page.add(search);
        page.add(VantaUiNode.text("Search Vanta features, supported integrations and their settings.",
                MenuTheme.textDim()).font(MenuTheme.FONT_UI).height(20));

        List<Hit> hits = collect(host, normalized);
        VantaUiNode results = VantaUiNode.column(8, 8).flex(1).scrollable();
        if (normalized.isEmpty()) {
            results.add(VantaUiNode.spacer(28));
            results.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                    MenuTheme.textCentered(g, f, "Start typing to search names, descriptions and settings.",
                            x + w / 2, y + h / 2, MenuTheme.textMuted(), MenuTheme.FONT_UI)).height(34));
        } else if (hits.isEmpty()) {
            results.add(VantaUiNode.spacer(28));
            results.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                    MenuTheme.textCentered(g, f, "No matching settings or features.",
                            x + w / 2, y + h / 2, MenuTheme.textMuted(), MenuTheme.FONT_UI)).height(34));
        } else {
            results.add(VantaUiNode.text(hits.size() + " result" + (hits.size() == 1 ? "" : "s"),
                    MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(18));
            for (Hit hit : hits) {
                VantaUiNode row = VantaUiNode.row(12, 12).height(64).padding(10)
                        .background(MenuTheme.row()).border(MenuTheme.borderRest()).radius(11)
                        .align(VantaUiNode.Alignment.CENTER);
                VantaUiNode labels = VantaUiNode.column(3, 0).flex(1);
                labels.add(VantaUiNode.text(hit.title(), MenuTheme.ink())
                        .font(MenuTheme.FONT_MEDIUM).height(18));
                labels.add(VantaUiNode.text(hit.detail(), MenuTheme.textMuted())
                        .font(MenuTheme.FONT_SMALL).height(16));
                row.add(labels);
                row.add(MenuComponents.button(host.font(), "Open", Icon.ARROW_RIGHT, true,
                        () -> open(host, hit)).size(104, 34));
                results.add(row);
            }
        }
        page.add(results);
        return page;
    }

    private static List<Hit> collect(MenuHost host, String query) {
        if (query.isBlank()) return List.of();
        List<Hit> hits = new ArrayList<>();
        for (ModEntry entry : host.catalog().entries()) {
            boolean builtIn = entry.isBuiltIn() && !entry.id().equals("vanta:anchoroptimizer");
            boolean supportedIntegration = SEARCHABLE_MODS.contains(entry.id());
            if (!builtIn && !supportedIntegration) continue;

            boolean modMatched = matches(query, entry.name(), entry.id(), entry.description());
            if (!modMatched) {
                for (String term : MOD_SETTING_SEARCH_TERMS.getOrDefault(entry.id(), List.of())) {
                    if (matches(query, term)) {
                        add(hits, new Hit(term, entry.name() + "  ·  Setting", entry.id(), false));
                        modMatched = true;
                    }
                }
            }
            if (modMatched) {
                add(hits, new Hit(entry.name(), entry.id() + "  ·  Mod", entry.id(), false));
            }
            ModDescriptor descriptor = entry.descriptor();
            if (descriptor == null) continue;
            for (SettingDefinition<?> setting : descriptor.settings()) {
                if (matchesSetting(query, setting)) {
                    add(hits, new Hit(setting.name(), entry.name() + "  ·  " + setting.id(),
                            entry.id(), false));
                }
            }
            for (FeatureDescriptor feature : descriptor.features()) {
                if (feature.id().equals("anchor_optimizer")) continue;
                if (feature.matches(query)) {
                    add(hits, new Hit(feature.name(), entry.name() + "  ·  " + feature.category(),
                            entry.id(), false));
                }
                for (SettingDefinition<?> setting : feature.allSettings()) {
                    if (matchesSetting(query, setting)) {
                        add(hits, new Hit(setting.name(), entry.name() + " / " + feature.name()
                                + "  ·  " + setting.id(), entry.id(), false));
                    }
                }
            }
        }

        for (FeatureDescriptor feature : VantaClientApi.getRegisteredFeatures()) {
            if (!"dropperutils".equals(feature.ownerModId()) || feature.id().equals("anchor_optimizer")) continue;
            if (feature.matches(query)) {
                String target = host.catalog().entries().stream()
                        .filter(entry -> entry.isBuiltIn() && entry.name().equalsIgnoreCase(feature.name()))
                        .map(ModEntry::id).findFirst().orElse(null);
                if (target != null) {
                    add(hits, new Hit(feature.name(), "Vanta Client  ·  " + feature.category(), target, true));
                }
            }
            for (SettingDefinition<?> setting : feature.allSettings()) {
                if (!matchesSetting(query, setting)) continue;
                String target = host.catalog().entries().stream()
                        .filter(entry -> entry.isBuiltIn() && entry.name().equalsIgnoreCase(feature.name()))
                        .map(ModEntry::id).findFirst().orElse(null);
                if (target != null) {
                    add(hits, new Hit(setting.name(), feature.name() + "  ·  " + setting.id(), target, true));
                }
            }
        }
        return List.copyOf(hits.subList(0, Math.min(hits.size(), 100)));
    }

    private static boolean matchesSetting(String query, SettingDefinition<?> setting) {
        if (matches(query, setting.id(), setting.name(), setting.description())) return true;
        for (String keyword : setting.keywords()) if (matches(query, keyword)) return true;
        return false;
    }

    private static boolean matches(String query, String... values) {
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).contains(query)) return true;
        }
        return false;
    }

    private static void add(List<Hit> hits, Hit hit) {
        if (hits.size() < 250) hits.add(hit);
    }

    private static void open(MenuHost host, Hit hit) {
        if (host.catalog().find(hit.ownerId()) != null) {
            host.navigate(new MenuHost.Route(MenuHost.Page.MOD, hit.ownerId()));
        } else {
            host.navigate(new MenuHost.Route(MenuHost.Page.INTEGRATION, hit.ownerId()));
        }
    }
}
