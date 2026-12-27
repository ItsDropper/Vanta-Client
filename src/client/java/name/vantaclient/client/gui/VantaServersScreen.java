package name.vantaclient.client.gui;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.framework.VantaUiRuntime;
import name.vantaclient.client.gui.menu.MenuComponents;
import name.vantaclient.client.gui.menu.MenuIcons;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.util.ServerFolders;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Vanta's server list. Replaces vanilla's multiplayer screen: real server icons, live status,
 * a compact or roomy layout, sorting, and add / edit / direct connect as small panels.
 */
public final class VantaServersScreen extends Screen implements VantaCompose.Screen, name.vantaclient.client.gui.lobby.VantaLobbyBackdrop {
    private enum Panel { NONE, ADD, EDIT, DIRECT, DELETE, FOLDERS }

    private static final int MAX_WIDTH = 1400;
    private static final int LIST_WIDTH = 470;
    private static final int DETAIL_WIDTH = 330;
    private static final int MAX_HEIGHT = 560;
    private static final List<String> SORTS = List.of("Saved order", "Recent", "Name", "Players", "Ping");
    private static final String FILTER_NONE = "none";
    private static final String FILTER_FOLDER = "folder:";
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
    private String fieldFolder = "";
    private final Map<String, String> folderEdits = new HashMap<>();
    private String newFolderName = "";
    private int fieldPack;
    private boolean rebuildQueued;
    private float panelOpen;
    private long lastNanos;
    private long lastClick;
    private long selectedAt;

    public VantaServersScreen(Screen parent) {
        super(Component.literal("Multiplayer"));
        this.parent = parent;
    }

    // ------------------------------------------------------------------ data

    @Override
    protected void init() {
        preferences = VantaClientPreferences.get();
        if (servers == null) {
            // Only on the first open: a window resize re-runs init and must not ping everything again.
            servers = new ServerList(minecraft);
            servers.load();
            if (pinger == null) pinger = new ServerStatusPinger();
            refreshServers();
        }
        rebuildUi();
    }

    private void refreshServers() {
        List<ServerData> list = new ArrayList<>();
        for (int i = 0; i < servers.size(); i++) list.add(servers.get(i));
        validateFilter();
        String sort = preferences.serverSort == null ? SORTS.get(0) : preferences.serverSort;
        switch (sort) {
            case "Name" -> list.sort(Comparator.comparing((ServerData d) -> d.name.toLowerCase(Locale.ROOT)));
            case "Players" -> list.sort(Comparator.comparingInt((ServerData d) -> -online(d)));
            case "Ping" -> list.sort(Comparator.comparingLong((ServerData d) -> d.state() == ServerData.State.SUCCESSFUL ? d.ping : Long.MAX_VALUE));
            case "Recent" -> ServerFolders.sortByRecent(list, d -> d.ip, preferences.serverLastJoined);
            default -> { }
        }
        list.removeIf(d -> !passesFilter(d));
        view = list;
        if (selected != null && !list.contains(selected)) selected = null;
        if (selected == null && !list.isEmpty()) {
            selected = list.get(0);
            selectedAt = System.currentTimeMillis();
        }
        pingAll();
    }

    /** Servers in a folder; a null folder counts the servers that are in none. */
    private int countIn(String folder) {
        int count = 0;
        for (int i = 0; i < servers.size(); i++) {
            String of = ServerFolders.folderOf(preferences.serverFolders, servers.get(i).ip);
            if (folder == null ? of.isEmpty() : of.equalsIgnoreCase(folder)) count++;
        }
        return count;
    }

    private boolean passesFilter(ServerData data) {
        String filter = preferences.serverFolderFilter;
        if (filter == null || filter.isEmpty()) return true;
        String folder = ServerFolders.folderOf(preferences.serverFolders, data.ip);
        if (filter.equals(FILTER_NONE)) return folder.isEmpty();
        return filter.startsWith(FILTER_FOLDER) && folder.equalsIgnoreCase(filter.substring(FILTER_FOLDER.length()));
    }

    /** Drops a filter that points at a folder that no longer exists. */
    private void validateFilter() {
        String filter = preferences.serverFolderFilter;
        if (filter != null && filter.startsWith(FILTER_FOLDER)) {
            String name = filter.substring(FILTER_FOLDER.length());
            boolean known = preferences.serverFolderOrder.stream().anyMatch(name::equalsIgnoreCase);
            if (!known) preferences.serverFolderFilter = "";
        }
    }

    /** Name resolution blocks, so pings run off the render thread, as vanilla's own list does. */
    private static final java.util.concurrent.ExecutorService PING_POOL = java.util.concurrent.Executors.newFixedThreadPool(4, task -> {
        Thread thread = new Thread(task, "Vanta server pinger");
        thread.setDaemon(true);
        return thread;
    });

    private void pingAll() {
        pinger.removeAll();
        var group = EventLoopGroupHolder.remote(minecraft.options.useNativeTransport());
        ServerStatusPinger activePinger = pinger;
        for (ServerData data : view) {
            data.setState(ServerData.State.INITIAL);
            PING_POOL.submit(() -> {
                try {
                    activePinger.pingServer(data, () -> {}, () -> {}, group);
                } catch (Exception error) {
                    data.setState(ServerData.State.UNREACHABLE);
                }
            });
        }
    }

    private static int online(ServerData data) {
        return data.state() == ServerData.State.SUCCESSFUL && data.players != null ? data.players.online() : -1;
    }

    private void join(ServerData data) {
        if (data == null || data.ip == null || data.ip.isBlank()) return;
        preferences.lastServerIp = data.ip;
        ServerFolders.recordJoin(preferences.serverLastJoined, data.ip, System.currentTimeMillis());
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
            String oldKey = ServerFolders.normalize(editing.ip);
            if (!oldKey.equals(ServerFolders.normalize(address))) {
                preferences.serverFolders.remove(oldKey);
                Long joined = preferences.serverLastJoined.remove(oldKey);
                if (joined != null) preferences.serverLastJoined.put(ServerFolders.normalize(address), joined);
            }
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
        if (panel != Panel.DIRECT) {
            ServerFolders.assign(preferences.serverFolders, preferences.serverFolderOrder, address, fieldFolder);
            VantaClientPreferences.save();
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
            String key = ServerFolders.normalize(editing.ip);
            boolean sharedAddress = false;
            for (int i = 0; i < servers.size(); i++) {
                ServerData other = servers.get(i);
                if (other != editing && ServerFolders.normalize(other.ip).equals(key)) sharedAddress = true;
            }
            if (!sharedAddress) {
                preferences.serverFolders.remove(key);
                preferences.serverLastJoined.remove(key);
                VantaClientPreferences.save();
            }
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
        fieldFolder = target == null ? "" : ServerFolders.folderOf(preferences.serverFolders, target.ip);
        folderEdits.clear();
        newFolderName = "";
        queueRebuild();
    }

    /** Opens the add-server panel; used by the screenshot test. */
    void showAddPanelForTest() {
        openPanel(Panel.ADD, null);
    }

    /** Applies renames typed in the folder panel and closes it. */
    private void commitFolders() {
        for (String folder : new ArrayList<>(preferences.serverFolderOrder)) {
            String edited = folderEdits.get(folder);
            if (edited != null && !edited.isBlank() && !edited.equals(folder)) {
                String wasFilter = preferences.serverFolderFilter;
                if (ServerFolders.rename(preferences.serverFolders, preferences.serverFolderOrder, folder, edited)
                        && wasFilter.equals(FILTER_FOLDER + folder)) {
                    String renamed = ServerFolders.cleanName(edited);
                    for (String known : preferences.serverFolderOrder) if (known.equalsIgnoreCase(renamed)) renamed = known;
                    preferences.serverFolderFilter = FILTER_FOLDER + renamed;
                }
            }
        }
        ServerFolders.create(preferences.serverFolderOrder, newFolderName);
        VantaClientPreferences.save();
        closePanel();
        refreshServers();
        queueRebuild();
    }

    /** Opens the folder panel; used by the screenshot test. */
    void showFolderPanelForTest() {
        openPanel(Panel.FOLDERS, null);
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

    /** A side panel drawn like Vanta's other windows, so the multiplayer screen matches them. */
    private static VantaUiNode litPanel(VantaUiNode content, int width) {
        VantaUiNode panel = VantaUiNode.stack(0).width(width);
        panel.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                MenuTheme.window(g, x, y, w, h, 18, st.mouseX(), st.mouseY())));
        panel.add(content);
        return panel;
    }

    private VantaUiNode buildRoot() {
        VantaUiNode shell = VantaUiNode.stack(0);
        VantaUiNode page = VantaUiNode.row(16, 26);

        // Left: the list. Right: the selected server. The middle stays open for the lobby.
        VantaUiNode list = VantaUiNode.column(10, 18).width(LIST_WIDTH);
        VantaUiNode bar = VantaUiNode.row(10, 0).height(60).align(VantaUiNode.Alignment.CENTER);
        bar.add(MenuComponents.iconButton(MenuIcons.Icon.ARROW_LEFT, "Back", true, this::onClose));
        bar.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.text(g, f, "Multiplayer", x + 4, y + h / 2 - 8, MenuTheme.ink(), MenuTheme.FONT_HEADING);
            int count = view.size();
            int up = 0;
            for (ServerData data : view) if (data.state() == ServerData.State.SUCCESSFUL) up++;
            String line = count == 0 ? "No servers saved yet" : up + " of " + count + " online";
            MenuTheme.text(g, f, line, x + 4, y + h / 2 + 14, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }).flex(1).height(44));
        bar.add(MenuComponents.iconButton(MenuIcons.Icon.RESET, "Refresh", true, this::pingAll));
        bar.add(MenuComponents.iconButton(MenuIcons.Icon.PLUS, "Add server", true, () -> openPanel(Panel.ADD, null)));
        list.add(bar);

        VantaUiNode options = VantaUiNode.row(6, 0).height(36).align(VantaUiNode.Alignment.CENTER);
        List<String> sortLabels = new ArrayList<>();
        for (String sort : SORTS) sortLabels.add("Sort: " + sort);
        options.add(VantaUiNode.dropdown("", sortLabels,
                () -> "Sort: " + (preferences.serverSort == null || !SORTS.contains(preferences.serverSort) ? SORTS.get(0) : preferences.serverSort),
                v -> {
                    preferences.serverSort = v.substring("Sort: ".length());
                    VantaClientPreferences.save();
                    refreshServers();
                    queueRebuild();
                }).menuStyle().width(164).height(34));
        List<String> folderLabels = new ArrayList<>();
        List<String> folderKeys = new ArrayList<>();
        folderLabels.add("All servers (" + servers.size() + ")");
        folderKeys.add("");
        for (String folder : preferences.serverFolderOrder) {
            folderLabels.add(MenuTheme.fit(font, folder, 150, MenuTheme.FONT_MEDIUM) + " (" + countIn(folder) + ")");
            folderKeys.add(FILTER_FOLDER + folder);
        }
        if (!preferences.serverFolderOrder.isEmpty()) {
            folderLabels.add("No folder (" + countIn(null) + ")");
            folderKeys.add(FILTER_NONE);
        }
        List<String> labels = List.copyOf(folderLabels);
        List<String> keys = List.copyOf(folderKeys);
        options.add(VantaUiNode.dropdown("", labels, () -> {
            int at = keys.indexOf(preferences.serverFolderFilter == null ? "" : preferences.serverFolderFilter);
            return labels.get(Math.max(0, at));
        }, v -> {
            int at = labels.indexOf(v);
            preferences.serverFolderFilter = at < 0 ? "" : keys.get(at);
            VantaClientPreferences.save();
            refreshServers();
            queueRebuild();
        }).menuStyle().flex(1).height(34));
        options.add(MenuComponents.iconButton(MenuIcons.Icon.FOLDER, "Manage folders", true, () -> openPanel(Panel.FOLDERS, null)));
        options.add(MenuComponents.chip(font, null, preferences.serverCompact ? "Compact" : "Roomy", false, () -> {
            preferences.serverCompact = !preferences.serverCompact;
            VantaClientPreferences.save();
            queueRebuild();
        }));
        list.add(options);

        VantaUiNode body = VantaUiNode.column(8, 0).flex(1).scrollable();
        if (view.isEmpty()) {
            body.add(VantaUiNode.paragraph(servers.size() > 0
                    ? "No servers in this folder. Pick another folder above."
                    : "Add a server to see its icon, players and ping here.", MenuTheme.textDim(), 2));
        }
        boolean grouped = (preferences.serverFolderFilter == null || preferences.serverFolderFilter.isEmpty())
                && !preferences.serverFolderOrder.isEmpty();
        if (grouped) {
            for (ServerFolders.Group<ServerData> group : ServerFolders.group(view, d -> d.ip,
                    preferences.serverFolders, preferences.serverFolderOrder)) {
                if (group.items().isEmpty()) continue;
                String title = group.folder().isEmpty() ? "No folder" : group.folder();
                int total = group.items().size();
                body.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
                    MenuIcons.draw(g, MenuIcons.Icon.FOLDER, x + 2, y + h / 2 - 7, 14, MenuTheme.textMuted());
                    String label = MenuTheme.fit(f, title, w - 60, MenuTheme.FONT_SMALL);
                    MenuTheme.text(g, f, label, x + 22, y + h / 2 - 5, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
                    String count = String.valueOf(total);
                    MenuTheme.text(g, f, count, x + w - MenuTheme.width(f, count, MenuTheme.FONT_SMALL) - 12, y + h / 2 - 5,
                            MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
                }).height(24));
                for (ServerData data : group.items()) body.add(serverRow(data, view.indexOf(data)));
            }
        } else {
            for (int i = 0; i < view.size(); i++) body.add(serverRow(view.get(i), i));
        }
        list.add(body);
        page.add(litPanel(list, LIST_WIDTH));

        page.add(VantaUiNode.spacer(1).flex(1));

        VantaUiNode detail = VantaUiNode.column(10, 22).width(DETAIL_WIDTH);
        detail.add(VantaUiNode.canvas(this::drawDetail).flex(1));
        VantaUiNode joinRow = VantaUiNode.row(0, 0).height(44);
        joinRow.add(MenuComponents.button(font, "Join server", null, true, () -> join(selected)).flex(1));
        detail.add(joinRow);
        VantaUiNode secondary = VantaUiNode.row(8, 0).height(40);
        secondary.add(MenuComponents.button(font, "Edit", null, false, () -> {
            if (selected != null) openPanel(Panel.EDIT, selected);
        }).flex(1));
        secondary.add(MenuComponents.button(font, "Remove", null, false, () -> {
            if (selected != null) openPanel(Panel.DELETE, selected);
        }).flex(1));
        detail.add(secondary);
        VantaUiNode directRow = VantaUiNode.row(0, 0).height(40);
        directRow.add(MenuComponents.button(font, "Direct connect", null, false, () -> openPanel(Panel.DIRECT, null)).flex(1));
        detail.add(directRow);
        page.add(litPanel(detail, DETAIL_WIDTH));

        shell.add(page);
        if (panel != Panel.NONE) shell.add(buildPanel());
        return shell;
    }

    private static int glass() {
        return MenuTheme.alpha(MenuTheme.panelBottom(), 205);
    }

    private VantaUiNode serverRow(ServerData data, int index) {
        boolean compact = preferences.serverCompact;
        int rowHeight = compact ? 54 : 74;
        int iconSize = compact ? 38 : 52;
        VantaUiNode row = VantaUiNode.row(12, 12).height(rowHeight)
                .background(MenuTheme.row()).border(MenuTheme.t(0x1CFFFFFF)).radius(14)
                .align(VantaUiNode.Alignment.CENTER);
        row.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            float lit = rowLight(data, st.hover());
            if (lit > 0.01f) {
                // An accent rail slides in on the left edge for the hovered or selected row.
                int railH = Math.round((h + 14) * lit);
                MenuTheme.fill(g, x - 10, y + (h - railH) / 2, 3, railH, 2, MenuTheme.alpha(MenuTheme.accent(), 230));
            }
            drawIcon(g, f, data, x, y, w);
        }).size(iconSize, iconSize));
        row.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            if (st.hover() > 0.01f && selected != data) MenuTheme.fill(g, x - 6, y - 6, w + 12, h + 12, 10,
                    MenuTheme.alpha(MenuTheme.wash(), Math.round(14 * st.hover())));
            drawInfo(g, f, data, x, y, w, h, compact);
        }).flex(1).height(rowHeight - 20).onClick(() -> {
            long now = System.currentTimeMillis();
            if (selected == data && now - lastClick < 350L) join(data);
            if (selected != data) selectedAt = now;
            selected = data;
            lastClick = now;
        }));
        return row;
    }

    private float rowLight(ServerData data, float hover) {
        return selected == data ? 1.0f : Math.max(0.0f, hover * 0.6f);
    }

    private void drawIcon(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, ServerData data, int x, int y, int size) {
        byte[] icon = data.getIconBytes();
        if (icon != null && icon.length > 0) {
            Vg.imagePng(g, "server:" + data.ip + ":" + Arrays.hashCode(icon), icon, x, y, size, size);
            MenuTheme.outline(g, x, y, size, size, 8, MenuTheme.t(0x30FFFFFF));
            return;
        }
        float hue = ((data.name.hashCode() & 0x7FFFFFFF) % 360) / 360.0f;
        int base = java.awt.Color.HSBtoRGB(hue, 0.38f, 0.55f) | 0xFF000000;
        MenuTheme.fill(g, x, y, size, size, 10, MenuTheme.mix(base, 0xFF101113, 0.45f));
        String letter = data.name.isBlank() ? "?" : data.name.substring(0, 1).toUpperCase(Locale.ROOT);
        MenuTheme.textCentered(g, f, letter, x + size / 2, y + size / 2, 0xFFFFFFFF, MenuTheme.FONT_HEADING);
    }

    private static int statusColor(ServerData data) {
        return switch (data.state()) {
            case SUCCESSFUL -> 0xFF3DD68C;
            case UNREACHABLE -> 0xFFE5484D;
            case INCOMPATIBLE -> 0xFFF2C14E;
            default -> 0xFF7C8494;
        };
    }

    private static String statusLabel(ServerData data) {
        return switch (data.state()) {
            case SUCCESSFUL -> "Online";
            case UNREACHABLE -> "Offline";
            case INCOMPATIBLE -> "Incompatible";
            default -> "Checking";
        };
    }

    /** Four ascending bars, filled by how good the ping is. */
    private static void signal(GuiGraphicsExtractor g, int x, int baseY, long ping, boolean live) {
        int lit = !live ? 0 : ping < 60 ? 4 : ping < 120 ? 3 : ping < 250 ? 2 : 1;
        int color = lit >= 3 ? 0xFF3DD68C : lit == 2 ? 0xFFF2C14E : 0xFFE5484D;
        for (int i = 0; i < 4; i++) {
            int barH = 5 + i * 3;
            MenuTheme.fill(g, x + i * 6, baseY - barH, 4, barH, 2,
                    i < lit ? color : MenuTheme.alpha(MenuTheme.wash(), 40));
        }
    }

    private void drawInfo(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, ServerData data,
                          int x, int y, int w, int h, boolean compact) {
        boolean live = data.state() == ServerData.State.SUCCESSFUL;
        int signalW = 22;
        int nameW = Math.max(40, w - signalW - 10);
        int top = y + (compact ? h / 2 : 9);
        MenuTheme.text(g, f, MenuTheme.fit(f, data.name, nameW, MenuTheme.FONT_MEDIUM), x, top,
                MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
        signal(g, x + w - signalW + 2, top + 8, data.ping, live);
        if (compact) return;
        String line = live && data.players != null
                ? String.format(Locale.ROOT, "%,d / %,d players", data.players.online(), data.players.max())
                : statusLabel(data);
        MenuTheme.dot(g, x + 4, y + 31, 7, statusColor(data));
        MenuTheme.text(g, f, MenuTheme.fit(f, line, w - 16, MenuTheme.FONT_SMALL), x + 14, y + 31,
                MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        if (live && data.players != null && data.players.max() > 0) {
            float fill = Math.min(1.0f, data.players.online() / (float) data.players.max());
            MenuTheme.fill(g, x, y + h - 6, w, 4, 2, MenuTheme.alpha(MenuTheme.wash(), 30));
            int bar = Math.max(4, Math.round(w * fill));
            MenuTheme.fill(g, x, y + h - 6, bar, 4, 2, MenuTheme.alpha(MenuTheme.accent(), 210));
        }
    }

    /** The selected server in full: large icon, status, message of the day, players and ping. */
    private void drawDetail(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, int x, int y, int w, int h,
                            VantaUiNode.PaintState st) {
        if (selected == null) {
            MenuTheme.textCentered(g, f, "Select a server", x + w / 2, y + h / 2 - 8, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            MenuTheme.textCentered(g, f, "Its details show up here.", x + w / 2, y + h / 2 + 12,
                    MenuTheme.textDim(), MenuTheme.FONT_SMALL);
            return;
        }
        ServerData data = selected;
        float t = Math.min(1.0f, (System.currentTimeMillis() - selectedAt) / 240.0f);
        float ease = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
        int lift = Math.round((1.0f - ease) * 10);
        int alpha = Math.round(255 * ease);
        int cy = y + lift;

        int iconSize = 76;
        int iconX = x + (w - iconSize) / 2;
        // A soft accent halo under the icon.
        MenuTheme.fill(g, iconX - 6, cy, iconSize + 12, iconSize + 12, 22, MenuTheme.alpha(MenuTheme.accent(), Math.round(34 * ease)));
        drawIcon(g, f, data, iconX, cy + 6, iconSize);

        MenuTheme.textCentered(g, f, MenuTheme.fit(f, data.name, w, MenuTheme.FONT_HEADING), x + w / 2, cy + 104,
                MenuTheme.alpha(MenuTheme.ink(), alpha), MenuTheme.FONT_HEADING);
        MenuTheme.textCentered(g, f, MenuTheme.fit(f, data.ip, w, MenuTheme.FONT_SMALL), x + w / 2, cy + 126,
                MenuTheme.alpha(MenuTheme.textMuted(), alpha), MenuTheme.FONT_SMALL);

        boolean live = data.state() == ServerData.State.SUCCESSFUL;
        String status = statusLabel(data);
        int statusW = MenuTheme.width(f, status, MenuTheme.FONT_SMALL) + 18;
        int chipX = x + (w - statusW) / 2;
        MenuTheme.dot(g, chipX + 4, cy + 148, 8, MenuTheme.alpha(statusColor(data), alpha));
        MenuTheme.text(g, f, status, chipX + 16, cy + 148, MenuTheme.alpha(MenuTheme.textDim(), alpha), MenuTheme.FONT_SMALL);

        int lineY = cy + 172;
        String motd = data.motd == null ? "" : data.motd.getString().replace('\n', ' ').trim();
        if (live && !motd.isEmpty()) {
            for (String line : wrap(f, motd, w - 8, 2)) {
                MenuTheme.textCentered(g, f, line, x + w / 2, lineY, MenuTheme.alpha(MenuTheme.textDim(), alpha), MenuTheme.FONT_SMALL);
                lineY += 16;
            }
        }

        // Rows are placed one after another and skipped when they would run into the buttons below.
        int bottom = y + h;
        int sectionY = lineY + 6;
        MenuTheme.fill(g, x, sectionY, w, 1, 0, MenuTheme.alpha(MenuTheme.wash(), 28));
        int rowY = sectionY + 18;
        MenuTheme.text(g, f, "Players", x, rowY, MenuTheme.alpha(MenuTheme.textMuted(), alpha), MenuTheme.FONT_SMALL);
        String players = live && data.players != null
                ? String.format(Locale.ROOT, "%,d / %,d", data.players.online(), data.players.max()) : "No data";
        MenuTheme.text(g, f, players, x + w - MenuTheme.width(f, players, MenuTheme.FONT_SMALL), rowY,
                MenuTheme.alpha(MenuTheme.ink(), alpha), MenuTheme.FONT_SMALL);
        float fill = live && data.players != null && data.players.max() > 0
                ? Math.min(1.0f, data.players.online() / (float) data.players.max()) : 0.0f;
        MenuTheme.fill(g, x, rowY + 12, w, 6, 3, MenuTheme.alpha(MenuTheme.wash(), 30));
        if (fill > 0.0f) {
            MenuTheme.fill(g, x, rowY + 12, Math.max(6, Math.round(w * fill * ease)), 6, 3, MenuTheme.alpha(MenuTheme.accent(), 230));
        }

        rowY += 38;
        if (rowY + 8 <= bottom) {
            MenuTheme.text(g, f, "Ping", x, rowY, MenuTheme.alpha(MenuTheme.textMuted(), alpha), MenuTheme.FONT_SMALL);
            String ping = live ? data.ping + " ms" : "-";
            int pingW = MenuTheme.width(f, ping, MenuTheme.FONT_SMALL);
            MenuTheme.text(g, f, ping, x + w - pingW - 30, rowY, MenuTheme.alpha(MenuTheme.ink(), alpha), MenuTheme.FONT_SMALL);
            signal(g, x + w - 22, rowY + 8, data.ping, live);
        }

        String version = data.version == null ? "" : data.version.getString();
        if (!version.isEmpty()) {
            rowY += 26;
            if (rowY + 8 <= bottom) {
                MenuTheme.text(g, f, "Version", x, rowY, MenuTheme.alpha(MenuTheme.textMuted(), alpha), MenuTheme.FONT_SMALL);
                String fitted = MenuTheme.fit(f, version, w - 70, MenuTheme.FONT_SMALL);
                MenuTheme.text(g, f, fitted, x + w - MenuTheme.width(f, fitted, MenuTheme.FONT_SMALL), rowY,
                        MenuTheme.alpha(MenuTheme.ink(), alpha), MenuTheme.FONT_SMALL);
            }
        }
        String folder = ServerFolders.folderOf(preferences.serverFolders, data.ip);
        if (!folder.isEmpty()) {
            rowY += 26;
            if (rowY + 8 <= bottom) {
                MenuTheme.text(g, f, "Folder", x, rowY, MenuTheme.alpha(MenuTheme.textMuted(), alpha), MenuTheme.FONT_SMALL);
                String fitted = MenuTheme.fit(f, folder, w - 70, MenuTheme.FONT_SMALL);
                MenuTheme.text(g, f, fitted, x + w - MenuTheme.width(f, fitted, MenuTheme.FONT_SMALL), rowY,
                        MenuTheme.alpha(MenuTheme.ink(), alpha), MenuTheme.FONT_SMALL);
            }
        }
    }

    private static List<String> wrap(net.minecraft.client.gui.Font f, String text, int maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (MenuTheme.width(f, candidate, MenuTheme.FONT_SMALL) <= maxWidth || current.isEmpty()) {
                current = new StringBuilder(candidate);
            } else {
                lines.add(current.toString());
                current = new StringBuilder(word);
                if (lines.size() == maxLines) break;
            }
        }
        if (lines.size() < maxLines && !current.isEmpty()) lines.add(current.toString());
        if (lines.size() == maxLines) lines.set(maxLines - 1, MenuTheme.fit(f, lines.get(maxLines - 1), maxWidth, MenuTheme.FONT_SMALL));
        return lines;
    }

    private VantaUiNode buildPanel() {
        boolean form = panel == Panel.ADD || panel == Panel.EDIT || panel == Panel.DIRECT;
        int panelWidth = 440;
        int panelHeight = panel == Panel.FOLDERS ? 400 : form ? (panel == Panel.DIRECT ? 250 : 430) : 190;

        VantaUiNode layer = VantaUiNode.stack(0);
        layer.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                MenuTheme.fill(g, x, y, w, h, 18, MenuTheme.alpha(0xFF000000, Math.round(120 * Math.min(1.0f, panelOpen)))))
                .onClick(this::closePanel));

        VantaUiNode card = VantaUiNode.column(12, 24).width(panelWidth).height(panelHeight)
                .background(MenuTheme.panelBottom()).border(MenuTheme.t(0x38FFFFFF)).radius(14);
        String title = switch (panel) {
            case ADD -> "Add server";
            case EDIT -> "Edit server";
            case DIRECT -> "Direct connect";
            case FOLDERS -> "Manage folders";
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
            if (panel != Panel.DIRECT) {
                card.add(VantaUiNode.text("Folder", MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(16));
                card.add(VantaUiNode.textField("No folder", () -> fieldFolder, v -> fieldFolder = v, ServerFolders.MAX_NAME)
                        .menuStyle().height(36));
                if (!preferences.serverFolderOrder.isEmpty()) {
                    card.add(VantaUiNode.paragraph("Existing: " + String.join(", ", preferences.serverFolderOrder),
                            MenuTheme.textMuted(), 2));
                }
            }
            card.add(VantaUiNode.spacer(1).flex(1));
            VantaUiNode actions = VantaUiNode.row(10, 0).height(40);
            actions.add(VantaUiNode.spacer(1).flex(1));
            actions.add(MenuComponents.button(font, "Cancel", null, false, this::closePanel));
            actions.add(MenuComponents.button(font, panel == Panel.DIRECT ? "Join" : "Save", null, true, this::saveForm));
            card.add(actions);
        } else if (panel == Panel.FOLDERS) {
            buildFolderPanel(card);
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

    private void buildFolderPanel(VantaUiNode card) {
        card.add(VantaUiNode.paragraph("Folders group your servers. Give a server a folder from its Edit panel.",
                MenuTheme.textDim(), 2));
        VantaUiNode rows = VantaUiNode.column(8, 0).flex(1).scrollable();
        List<String> order = preferences.serverFolderOrder;
        if (order.isEmpty()) {
            rows.add(VantaUiNode.paragraph("No folders yet. Name one below to create it.", MenuTheme.textMuted(), 2));
        }
        for (String folder : new ArrayList<>(order)) {
            VantaUiNode row = VantaUiNode.row(6, 0).height(36).align(VantaUiNode.Alignment.CENTER);
            row.add(VantaUiNode.textField(folder, () -> folderEdits.getOrDefault(folder, folder),
                    v -> folderEdits.put(folder, v), ServerFolders.MAX_NAME).menuStyle().flex(1).height(36));
            int count = countIn(folder);
            row.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                    MenuTheme.textCentered(g, f, String.valueOf(count), x + w / 2, y + h / 2, MenuTheme.textMuted(), MenuTheme.FONT_SMALL))
                    .size(26, 36));
            row.add(MenuComponents.iconButton(MenuIcons.Icon.CHEVRON_UP, "Move up", order.indexOf(folder) > 0, () -> {
                ServerFolders.move(order, folder, -1);
                VantaClientPreferences.save();
                queueRebuild();
            }));
            row.add(MenuComponents.iconButton(MenuIcons.Icon.CHEVRON_DOWN, "Move down", order.indexOf(folder) < order.size() - 1, () -> {
                ServerFolders.move(order, folder, 1);
                VantaClientPreferences.save();
                queueRebuild();
            }));
            row.add(MenuComponents.iconButton(MenuIcons.Icon.TRASH, "Delete folder (servers stay)", true, () -> {
                ServerFolders.delete(preferences.serverFolders, order, folder);
                folderEdits.remove(folder);
                VantaClientPreferences.save();
                refreshServers();
                queueRebuild();
            }));
            rows.add(row);
        }
        card.add(rows);
        card.add(VantaUiNode.text("New folder", MenuTheme.textMuted()).font(MenuTheme.FONT_SMALL).height(16));
        card.add(VantaUiNode.textField("Survival, Minigames, Friends...", () -> newFolderName, v -> newFolderName = v,
                ServerFolders.MAX_NAME).menuStyle().height(36));
        VantaUiNode actions = VantaUiNode.row(10, 0).height(40);
        actions.add(VantaUiNode.spacer(1).flex(1));
        actions.add(MenuComponents.button(font, "Done", null, true, this::commitFolders));
        card.add(actions);
    }

    // ------------------------------------------------------------------ screen

    @Override
    public void tick() {
        super.tick();
        if (pinger != null) pinger.tick();
        if (runtime != null) runtime.tick();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1_000_000_000.0f);
        lastNanos = now;
        panelOpen = preferences.animations
                ? Math.min(1.0f, panelOpen + dt * 8.0f) : 1.0f;
        if (rebuildQueued) {
            rebuildQueued = false;
            rebuildUi();
        }
        name.vantaclient.client.gui.lobby.VantaLobbyScene.update(mouseX, mouseY, width, height);
        Vg.enter();
        try {
            VantaWidgetStyle.renderBackdrop(graphics, width, height);
            if (runtime != null) {
                runtime.setScale((float) preferences.uiScale);
                runtime.render(graphics, font, width, height, mouseX, mouseY);
            }
        } finally {
            Vg.exit();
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
        int key = event.key();
        if (key == 257 || key == 335) { // enter
            if (panel == Panel.FOLDERS) { commitFolders(); return true; }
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
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
