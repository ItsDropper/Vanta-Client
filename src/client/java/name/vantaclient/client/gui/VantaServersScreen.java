package name.vantaclient.client.gui;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.framework.VantaUiRuntime;
import name.vantaclient.client.gui.menu.MenuComponents;
import name.vantaclient.client.gui.menu.MenuIcons;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Vanta's server list. Replaces vanilla's multiplayer screen: real server icons, live status,
 * a compact or roomy layout, sorting, and add / edit / direct connect as small panels.
 */
public final class VantaServersScreen extends Screen implements VantaCompose.Screen {
    private enum Panel { NONE, ADD, EDIT, DIRECT, DELETE }

    private static final int MAX_WIDTH = 1000;
    private static final int MAX_HEIGHT = 560;
    private static final List<String> SORTS = List.of("Saved order", "Name", "Players", "Ping");
    private static final List<String> PACKS = List.of("Prompt", "Enabled", "Disabled");

    private final Screen parent;
    private VantaUiRuntime runtime;
    private VantaClientPreferences preferences;
    private ServerList servers;
    private ServerStatusPinger pinger;
    private List<ServerData> view = List.of();
    private ServerData selected;

    private Panel panel = Panel.NONE;
    private ServerData editing;
    private String fieldName = "";
    private String fieldAddress = "";
    private int fieldPack;
    private boolean rebuildQueued;
    private float panelOpen;
    private long lastNanos;

    public VantaServersScreen(Screen parent) {
        super(Component.literal("Multiplayer"));
        this.parent = parent;
    }

    // ------------------------------------------------------------------ data

    @Override
    protected void init() {
        preferences = VantaClientPreferences.get();
        servers = new ServerList(minecraft);
        servers.load();
        if (pinger == null) pinger = new ServerStatusPinger();
        refreshServers();
        rebuildUi();
    }

    private void refreshServers() {
        List<ServerData> list = new ArrayList<>();
        for (int i = 0; i < servers.size(); i++) list.add(servers.get(i));
        String sort = preferences.serverSort == null ? SORTS.get(0) : preferences.serverSort;
        switch (sort) {
            case "Name" -> list.sort(Comparator.comparing((ServerData d) -> d.name.toLowerCase(Locale.ROOT)));
            case "Players" -> list.sort(Comparator.comparingInt((ServerData d) -> -online(d)));
            case "Ping" -> list.sort(Comparator.comparingLong((ServerData d) -> d.state() == ServerData.State.SUCCESSFUL ? d.ping : Long.MAX_VALUE));
            default -> { }
        }
        view = list;
        if (selected != null && !list.contains(selected)) selected = null;
        pingAll();
    }

    private void pingAll() {
        pinger.removeAll();
        for (ServerData data : view) {
            data.setState(ServerData.State.INITIAL);
            try {
                pinger.pingServer(data, () -> {}, () -> {},
                        EventLoopGroupHolder.remote(minecraft.options.useNativeTransport()));
            } catch (Exception error) {
                data.setState(ServerData.State.UNREACHABLE);
            }
        }
    }

    private static int online(ServerData data) {
        return data.state() == ServerData.State.SUCCESSFUL && data.players != null ? data.players.online() : -1;
    }

    private void join(ServerData data) {
        if (data == null || data.ip == null || data.ip.isBlank()) return;
        preferences.lastServerIp = data.ip;
        VantaClientPreferences.save();
        ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(data.ip), data, false, null);
    }

    private void saveForm() {
        String address = fieldAddress.trim();
        if (address.isEmpty()) return;
        String name = fieldName.isBlank() ? address : fieldName.trim();
        if (panel == Panel.DIRECT) {
            ServerData direct = new ServerData(name, address, ServerData.Type.OTHER);
            closePanel();
            join(direct);
            return;
        }
        if (panel == Panel.EDIT && editing != null) {
            editing.name = name;
            editing.ip = address;
            editing.setResourcePackStatus(packStatus(fieldPack));
            servers.save();
        } else {
            ServerData added = new ServerData(name, address, ServerData.Type.OTHER);
            added.setResourcePackStatus(packStatus(fieldPack));
            servers.add(added, false);
            servers.save();
            selected = added;
        }
        closePanel();
        refreshServers();
        queueRebuild();
    }

    private static ServerData.ServerPackStatus packStatus(int index) {
        return switch (index) {
            case 1 -> ServerData.ServerPackStatus.ENABLED;
            case 2 -> ServerData.ServerPackStatus.DISABLED;
            default -> ServerData.ServerPackStatus.PROMPT;
        };
    }

    private static int packIndex(ServerData.ServerPackStatus status) {
        return status == ServerData.ServerPackStatus.ENABLED ? 1 : status == ServerData.ServerPackStatus.DISABLED ? 2 : 0;
    }

    private void deleteEditing() {
        if (editing != null) {
            servers.remove(editing);
            servers.save();
        }
        closePanel();
        refreshServers();
        queueRebuild();
    }

    private void openPanel(Panel next, ServerData target) {
        panel = next;
        editing = target;
        panelOpen = 0.0f;
        fieldName = target == null ? "" : target.name;
        fieldAddress = target == null ? "" : target.ip;
        fieldPack = target == null ? 0 : packIndex(target.getResourcePackStatus());
        queueRebuild();
    }

    /** Opens the add-server panel; used by the screenshot test. */
    void showAddPanelForTest() {
        openPanel(Panel.ADD, null);
    }

    private void closePanel() {
        panel = Panel.NONE;
        editing = null;
        queueRebuild();
    }

    private void queueRebuild() {
        rebuildQueued = true;
    }

    // ------------------------------------------------------------------ layout

    private void rebuildUi() {
        if (runtime != null) runtime.dispose();
        runtime = new VantaUiRuntime(buildRoot());
        runtime.setScale((float) preferences.uiScale);
        runtime.setZoom(zoom());
        runtime.setMaxViewportSize(MAX_WIDTH, MAX_HEIGHT);
        runtime.layout(font, width, height);
    }

    private float zoom() {
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        if (!Float.isFinite(guiScale) || guiScale <= 0) guiScale = 1.0f;
        float userScale = (float) preferences.uiScale;
        if (!Float.isFinite(userScale) || userScale <= 0) userScale = 1.0f;
        float fit = Math.min(width * guiScale * 0.94f / MAX_WIDTH, height * guiScale * 0.90f / MAX_HEIGHT) / userScale;
        float stepped = Math.round(fit * 8.0f) / 8.0f;
        return Math.max(0.5f, Math.min(3.0f, stepped));
    }

    private VantaUiNode buildRoot() {
        VantaUiNode shell = VantaUiNode.stack(0);
        shell.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.fill(g, x - 3, y + 4, w + 6, h + 4, 22, 0x1E000000);
            MenuTheme.gradient(g, x, y, w, h, 18, MenuTheme.panel(), MenuTheme.panelBottom());
            MenuTheme.outline(g, x, y, w, h, 18, MenuTheme.t(0x38FFFFFF));
        }));

        VantaUiNode page = VantaUiNode.column(0, 0);
        VantaUiNode bar = VantaUiNode.row(10, 22).height(84).align(VantaUiNode.Alignment.CENTER);
        bar.add(MenuComponents.iconButton(MenuIcons.Icon.ARROW_LEFT, "Back", true, this::onClose));
        bar.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.text(g, f, "Multiplayer", x + 6, y + h / 2 - 8, MenuTheme.ink(), MenuTheme.FONT_HEADING);
            int count = view.size();
            MenuTheme.text(g, f, count == 0 ? "No servers saved yet" : count + (count == 1 ? " server" : " servers"),
                    x + 6, y + h / 2 + 16, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }).flex(1).height(48));
        bar.add(MenuComponents.iconButton(MenuIcons.Icon.RESET, "Refresh", true, this::pingAll));
        bar.add(MenuComponents.button(font, "Direct connect", null, false, () -> openPanel(Panel.DIRECT, null)));
        bar.add(MenuComponents.button(font, "Add server", MenuIcons.Icon.PLUS, true, () -> openPanel(Panel.ADD, null)));
        page.add(bar);

        VantaUiNode options = VantaUiNode.row(8, 22).height(44).align(VantaUiNode.Alignment.CENTER);
        for (String sort : SORTS) {
            boolean on = sort.equals(preferences.serverSort == null ? SORTS.get(0) : preferences.serverSort);
            options.add(MenuComponents.chip(font, null, sort, on, () -> {
                preferences.serverSort = sort;
                VantaClientPreferences.save();
                refreshServers();
                queueRebuild();
            }));
        }
        options.add(VantaUiNode.spacer(1).flex(1));
        options.add(MenuComponents.chip(font, MenuIcons.Icon.LIST, preferences.serverCompact ? "Compact" : "Roomy", false, () -> {
            preferences.serverCompact = !preferences.serverCompact;
            VantaClientPreferences.save();
            queueRebuild();
        }));
        page.add(options);

        VantaUiNode body = VantaUiNode.column(10, 22).flex(1).scrollable();
        if (view.isEmpty()) {
            body.add(VantaUiNode.paragraph("Add a server to see its icon, players and ping here.", MenuTheme.textDim(), 2));
        }
        for (ServerData data : view) body.add(serverRow(data));
        page.add(body);
        shell.add(page);

        if (panel != Panel.NONE) shell.add(buildPanel());
        return shell;
    }

    private VantaUiNode serverRow(ServerData data) {
        boolean compact = preferences.serverCompact;
        int rowHeight = compact ? 56 : 80;
        int iconSize = compact ? 40 : 56;
        VantaUiNode row = VantaUiNode.row(12, 12).height(rowHeight)
                .background(MenuTheme.row()).border(MenuTheme.t(0x1FFFFFFF)).radius(14)
                .align(VantaUiNode.Alignment.CENTER);
        row.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> drawIcon(g, f, data, x, y, w))
                .size(iconSize, iconSize));
        row.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            if (selected == data) MenuTheme.outline(g, x - 6, y - 6, w + 12, h + 12, 12, MenuTheme.alpha(MenuTheme.accent(), 150));
            else if (st.hover() > 0.01f) MenuTheme.fill(g, x - 6, y - 6, w + 12, h + 12, 12,
                    MenuTheme.alpha(MenuTheme.wash(), Math.round(14 * st.hover())));
            drawInfo(g, f, data, x, y, w, h, compact);
        }).flex(1).height(rowHeight - 24).onClick(() -> selected = data));
        row.add(MenuComponents.button(font, "Join", null, true, () -> join(data)).height(36));
        row.add(MenuComponents.iconButton(MenuIcons.Icon.EDIT_HUD, "Edit", true, () -> openPanel(Panel.EDIT, data)));
        row.add(MenuComponents.iconButton(MenuIcons.Icon.TRASH, "Remove", true, () -> openPanel(Panel.DELETE, data)));
        return row;
    }

    private void drawIcon(GuiGraphics g, net.minecraft.client.gui.Font f, ServerData data, int x, int y, int size) {
        byte[] icon = data.getIconBytes();
        if (icon != null && icon.length > 0) {
            Vg.imagePng(g, "server:" + data.ip + ":" + Arrays.hashCode(icon), icon, x, y, size, size);
            MenuTheme.outline(g, x, y, size, size, 8, MenuTheme.t(0x30FFFFFF));
            return;
        }
        float hue = ((data.name.hashCode() & 0x7FFFFFFF) % 360) / 360.0f;
        int base = java.awt.Color.HSBtoRGB(hue, 0.38f, 0.55f) | 0xFF000000;
        MenuTheme.fill(g, x, y, size, size, 10, MenuTheme.mix(base, 0xFF0B111B, 0.45f));
        String letter = data.name.isBlank() ? "?" : data.name.substring(0, 1).toUpperCase(Locale.ROOT);
        MenuTheme.textCentered(g, f, letter, x + size / 2, y + size / 2, 0xFFFFFFFF, MenuTheme.FONT_HEADING);
    }

    private void drawInfo(GuiGraphics g, net.minecraft.client.gui.Font f, ServerData data,
                          int x, int y, int w, int h, boolean compact) {
        int dotColor;
        String status;
        switch (data.state()) {
            case SUCCESSFUL -> {
                dotColor = 0xFF3DD68C;
                String players = data.players != null ? String.format(Locale.ROOT, "%,d / %,d", data.players.online(), data.players.max()) : "Online";
                status = players + "   " + data.ping + " ms";
            }
            case UNREACHABLE -> { dotColor = 0xFFE5484D; status = "Offline"; }
            case INCOMPATIBLE -> { dotColor = 0xFFF2C14E; status = "Incompatible"; }
            default -> { dotColor = 0xFF7C8494; status = "Checking"; }
        }
        int statusW = MenuTheme.width(f, status, MenuTheme.FONT_SMALL);
        int dotArea = 18;
        MenuTheme.dot(g, x + w - statusW - dotArea + 4, y + (compact ? h / 2 : 10), 8, dotColor);
        MenuTheme.text(g, f, status, x + w - statusW, y + (compact ? h / 2 : 10), MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        int nameW = Math.max(40, w - statusW - dotArea - 12);
        MenuTheme.text(g, f, MenuTheme.fit(f, data.name, nameW, MenuTheme.FONT_MEDIUM), x, y + (compact ? h / 2 : 10),
                MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
        if (compact) return;
        String motd = data.motd == null ? "" : data.motd.getString().split("\n")[0].trim();
        if (!motd.isEmpty() && data.state() == ServerData.State.SUCCESSFUL) {
            MenuTheme.text(g, f, MenuTheme.fit(f, motd, w, MenuTheme.FONT_SMALL), x, y + 30, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }
        MenuTheme.text(g, f, MenuTheme.fit(f, data.ip, w, MenuTheme.FONT_SMALL), x, y + h - 8, MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
    }

    private VantaUiNode buildPanel() {
        boolean form = panel == Panel.ADD || panel == Panel.EDIT || panel == Panel.DIRECT;
        int panelWidth = 440;
        int panelHeight = form ? (panel == Panel.DIRECT ? 250 : 340) : 190;

        VantaUiNode layer = VantaUiNode.stack(0);
        layer.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                MenuTheme.fill(g, x, y, w, h, 18, MenuTheme.alpha(0xFF000000, Math.round(120 * Math.min(1.0f, panelOpen)))))
                .onClick(this::closePanel));

        VantaUiNode card = VantaUiNode.column(12, 24).width(panelWidth).height(panelHeight)
                .background(MenuTheme.panelBottom()).border(MenuTheme.t(0x38FFFFFF)).radius(18);
        String title = switch (panel) {
            case ADD -> "Add server";
            case EDIT -> "Edit server";
            case DIRECT -> "Direct connect";
            default -> "Remove server";
        };
        card.add(VantaUiNode.text(title, MenuTheme.ink()).font(MenuTheme.FONT_HEADING).height(28));

        if (form) {
            if (panel != Panel.DIRECT) {
                card.add(VantaUiNode.text("Name", MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(16));
                card.add(VantaUiNode.textField("My server", () -> fieldName, v -> fieldName = v, 64).menuStyle().height(36));
            }
            card.add(VantaUiNode.text("Address", MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(16));
            card.add(VantaUiNode.textField("play.example.net", () -> fieldAddress, v -> fieldAddress = v, 128).menuStyle().height(36));
            if (panel != Panel.DIRECT) {
                card.add(VantaUiNode.text("Server resource packs", MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(16));
                card.add(VantaUiNode.dropdown("", PACKS, () -> PACKS.get(fieldPack),
                        v -> fieldPack = Math.max(0, PACKS.indexOf(v))).menuStyle().height(36));
            }
            card.add(VantaUiNode.spacer(1).flex(1));
            VantaUiNode actions = VantaUiNode.row(10, 0).height(40);
            actions.add(VantaUiNode.spacer(1).flex(1));
            actions.add(MenuComponents.button(font, "Cancel", null, false, this::closePanel));
            actions.add(MenuComponents.button(font, panel == Panel.DIRECT ? "Join" : "Save", null, true, this::saveForm));
            card.add(actions);
        } else {
            String name = editing == null ? "this server" : editing.name;
            card.add(VantaUiNode.paragraph("Remove " + name + " from your list? This can't be undone.", MenuTheme.textDim(), 3));
            card.add(VantaUiNode.spacer(1).flex(1));
            VantaUiNode actions = VantaUiNode.row(10, 0).height(40);
            actions.add(VantaUiNode.spacer(1).flex(1));
            actions.add(MenuComponents.button(font, "Cancel", null, false, this::closePanel));
            actions.add(MenuComponents.button(font, "Remove", null, true, this::deleteEditing));
            card.add(actions);
        }

        VantaUiNode centreRow = VantaUiNode.row(0, 0).height(panelHeight);
        centreRow.add(VantaUiNode.spacer(1).flex(1));
        centreRow.add(card);
        centreRow.add(VantaUiNode.spacer(1).flex(1));
        VantaUiNode column = VantaUiNode.column(0, 0);
        column.add(VantaUiNode.spacer(1).flex(1));
        column.add(centreRow);
        column.add(VantaUiNode.spacer(1).flex(1));
        layer.add(column);
        return layer;
    }

    // ------------------------------------------------------------------ screen

    @Override
    public void tick() {
        super.tick();
        if (pinger != null) pinger.tick();
        if (runtime != null) runtime.tick();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1_000_000_000.0f);
        lastNanos = now;
        panelOpen = preferences.animations
                ? Math.min(1.0f, panelOpen + dt * 8.0f) : 1.0f;
        if (rebuildQueued) {
            rebuildQueued = false;
            rebuildUi();
        }
        VantaCompose.renderScrim(graphics, width, height);
        if (runtime != null) {
            runtime.setScale((float) preferences.uiScale);
            runtime.render(graphics, font, width, height, mouseX, mouseY);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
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
        int key = event.key();
        if (key == 257 || key == 335) { // enter
            if (panel != Panel.NONE && panel != Panel.DELETE) { saveForm(); return true; }
            if (panel == Panel.NONE && selected != null) { join(selected); return true; }
        }
        if (key == 256 && panel != Panel.NONE) { // escape closes the panel first
            closePanel();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (runtime != null && runtime.charTyped(event.codepoint())) return true;
        return super.charTyped(event);
    }

    @Override
    public void removed() {
        if (pinger != null) pinger.removeAll();
        if (runtime != null) runtime.dispose();
        super.removed();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
