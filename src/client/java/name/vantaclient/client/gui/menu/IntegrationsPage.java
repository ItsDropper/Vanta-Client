package name.vantaclient.client.gui.menu;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.setting.SettingDefinition;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.menu.MenuIcons.Icon;

import java.util.Arrays;
import java.util.List;

/** Vanta API integrations rendered as native pages inside the main Vanta settings shell. */
public final class IntegrationsPage {
    private IntegrationsPage() {}

    public static VantaUiNode build(MenuHost host, String selectedId) {
        VantaUiNode page = VantaUiNode.column(12, 18).flex(1);
        List<ModDescriptor> integrations = VantaClientApi.getRegisteredMods();
        if (selectedId == null) {
            page.add(VantaUiNode.text("MOD INTEGRATIONS", MenuTheme.textMuted())
                    .font(MenuTheme.FONT_SMALL).height(16));
            page.add(VantaUiNode.text("Settings contributed by mods through the Vanta Client API.",
                    MenuTheme.textDim()).font(MenuTheme.FONT_UI).height(22));
            VantaUiNode scroll = VantaUiNode.column(10, 12).flex(1).scrollable();
            if (integrations.isEmpty()) {
                scroll.add(VantaUiNode.spacer(28));
                scroll.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                        MenuTheme.textCentered(g, f, "No Vanta integrations are registered.",
                                x + w / 2, y + h / 2, MenuTheme.textMuted(), MenuTheme.FONT_UI))
                        .height(32));
            } else {
                scroll.add(VantaUiNode.text(integrations.size() + " registered integration"
                        + (integrations.size() == 1 ? "" : "s"), MenuTheme.textMuted())
                        .font(MenuTheme.FONT_SMALL).height(18));
                for (ModDescriptor descriptor : integrations) {
                    VantaUiNode row = VantaUiNode.row(16, 16).height(72)
                            .background(MenuTheme.row()).border(MenuTheme.t(0x26FFFFFF)).radius(12)
                            .align(VantaUiNode.Alignment.CENTER);
                    VantaUiNode labels = VantaUiNode.column(3, 0).flex(1);
                    labels.add(VantaUiNode.text(descriptor.displayName(), MenuTheme.ink())
                            .font(MenuTheme.FONT_MEDIUM).height(18));
                    String detail = descriptor.id()
                            + (descriptor.version().isBlank() ? "" : "  ·  " + descriptor.version())
                            + "  ·  " + descriptor.features().size() + " features, "
                            + (descriptor.settings().size() + descriptor.features().stream()
                                    .mapToInt(f -> f.allSettings().size()).sum()) + " settings";
                    labels.add(VantaUiNode.text(detail, MenuTheme.textMuted())
                            .font(MenuTheme.FONT_SMALL).height(16));
                    if (!descriptor.description().isBlank()) {
                        labels.add(VantaUiNode.text(descriptor.description(), MenuTheme.textDim())
                                .font(MenuTheme.FONT_SMALL).height(16));
                    }
                    row.add(labels);
                    row.add(MenuComponents.button(host.font(), "Configure", Icon.PREFERENCES, true,
                            () -> host.navigate(new MenuHost.Route(MenuHost.Page.INTEGRATION, descriptor.id())))
                            .size(116, 36));
                    scroll.add(row);
                }
            }
            page.add(scroll);
            return page;
        }

        ModDescriptor descriptor = integrations.stream()
                .filter(candidate -> candidate.id().equals(selectedId)).findFirst().orElse(null);
        if (descriptor == null) {
            page.add(VantaUiNode.text("This integration is no longer registered.",
                    MenuTheme.textMuted()).font(MenuTheme.FONT_UI));
            page.add(MenuComponents.button(host.font(), "Back to integrations", Icon.ARROW_LEFT,
                    false, () -> host.navigate(MenuHost.Route.of(MenuHost.Page.INTEGRATIONS))));
            return page;
        }

        page.add(VantaUiNode.text(descriptor.id()
                + (descriptor.version().isBlank() ? "" : "  ·  " + descriptor.version()),
                MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(18));
        if (!descriptor.description().isBlank()) {
            page.add(VantaUiNode.text(descriptor.description(), MenuTheme.textDim())
                    .font(MenuTheme.FONT_UI).height(34));
        }
        if (descriptor.settings().isEmpty() && descriptor.features().isEmpty()) {
            page.add(VantaUiNode.text("This integration does not expose configurable settings.",
                    MenuTheme.textMuted()).font(MenuTheme.FONT_UI));
        } else {
            page.add(ModSettingsPage.build(host, new ModEntry(descriptor.id(), descriptor.displayName(),
                    descriptor.description(), descriptor.version(), ModEntry.Group.OTHER, null,
                    descriptor, null, null, null)));
        }
        return page;
    }
}
