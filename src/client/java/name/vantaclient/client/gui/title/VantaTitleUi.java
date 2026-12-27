package name.vantaclient.client.gui.title;

import com.mojang.authlib.GameProfile;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.gui.VantaFonts;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.config.VantaClientPreferences.TitleStyle;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.gui.VantaSettingsScreen;
import name.vantaclient.client.gui.VantaWorldShareScreen;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import name.vantaclient.client.gui.lobby.VantaLobbyScene;
import name.vantaclient.client.gui.lobby.VantaLobbyWorld;
import name.vantaclient.client.init.Keybinds;
import name.vantaclient.mixin.accessor.ScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import name.vantaclient.client.gui.VantaText;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.storage.LevelSummary;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The Vanta title screen, painted over the live lobby world.
 *
 * Layout: a slim top bar (brand, tabs, actions), account / performance / link cards bottom left,
 * and a play card bottom right that launches real worlds and servers. Every interactive element
 * is a real widget, so focus, keyboard and click handling stay vanilla; the widgets draw nothing
 * themselves and this class paints them. Vanilla's Realms, Options and Quit buttons are reused.
 */
public final class VantaTitleUi {
    private static final String DISCORD_INVITE = "https://discord.gg/yG2CdjxYj";
    private static final FontDescription REGULAR = font("ui");
    private static final FontDescription MEDIUM = font("medium");
    private static final Identifier MARK = tex("mark_small");
    private static final Identifier ICON_CHAT = tex("chat");
    private static final Identifier ICON_BELL = tex("bell");
    private static final Identifier ICON_GRID = tex("grid");
    private static final Identifier ICON_CHEVRON = tex("chevron");
    private static final Identifier ICON_CHECK = tex("check");
    private static final Identifier ICON_CLOSE = tex("close");
    private static final Identifier SCRIM_LEFT = tex("scrim_left");
    private static final Identifier SCRIM_BOTTOM = tex("scrim_bottom");
    private static final Identifier SCRIM_TOP = tex("scrim_top");

    private static final Map<String, Integer> WIDTHS = new HashMap<>();
    private static final Map<String, Component> MEDIUM_COMPONENTS = new HashMap<>();
    private static final Map<String, Component> REGULAR_COMPONENTS = new HashMap<>();
    private static final VantaUiTheme THEME = new VantaUiTheme();

    private static int textDim() { return VantaUiTheme.surface(0xFFA3AFC3); }
    private static int textBright() { return VantaUiTheme.surface(0xFFFFFFFF); }
    private static int card() { return VantaUiTheme.surface(0xB80F1012); }
    private static int cardEdge() { return VantaUiTheme.surface(0x2EFFFFFF); }
    private static int panel() { return VantaUiTheme.surface(0xF2151618); }
    private static int panelEdge() { return VantaUiTheme.surface(0x2EFFFFFF); }
    private static final int GOOD = 0xFF45D6A0;
    private static final int BAD = 0xFFEF5D6B;
    private static final int WARN = 0xFFF2B84B;

    // ---- shared, screen-independent data (survives resizes and re-opening the title screen)
    private static Boolean modMenuPresent;
    private static UUID cachedProfileId;
    private static Supplier<PlayerSkin> cachedSkin;
    private static VantaTitleUi current;
    private static List<LevelSummary> worlds;
    private static long worldsLoadedAt;
    private static boolean worldsLoading;
    private static ServerStatusPinger pinger;
    private static final Map<String, ServerData> PING_CACHE = new HashMap<>();
    private static final Map<String, Long> PING_STARTED = new HashMap<>();

    private enum Tab { SINGLEPLAYER, MULTIPLAYER }

    /** One selectable thing in the play card: a world or a server. */
    private record Entry(String title, String key, LevelSummary world, ServerData server) {}

    private static final class Item {
        final String label;
        float hover;
        Item(String label) { this.label = label; }
    }

    private final Minecraft mc = Minecraft.getInstance();
    private final Screen screen;
    private final Map<AbstractButton, Item> items = new IdentityHashMap<>();
    private final List<AbstractButton> links = new ArrayList<>();
    private final AbstractButton[] styleItems = new AbstractButton[3];
    private final AbstractButton[] recent = new AbstractButton[3];
    private AbstractButton tabPlay, tabRealms, tabOptions, quit, menuSingle, menuMulti;
    private int heroX, heroY, heroW, heroH, menuRowH;
    private AbstractButton discord, bell, modMenu, vantaMenu, styleToggle, clear, scrim;
    private AbstractButton segSingle, segMulti, play, all;
    /** True while a popup or the narrator prompt owns the pointer. */
    public boolean blocksSceneInput() { return narratorOpen || tourStep >= 0 || styleOpen || notificationsOpen; }

    private AbstractButton narratorOn, narratorOff;
    private boolean narratorOpen;

    private static final int TOUR_STEPS = 6;
    private static final int MEMORY_LOW_MB = 3000;
    private static final String[] TOUR_TITLES = {"Play", "Account and shortcuts", "Vanta menu",
            "Notifications", "Menu style", "In game"};
    private static final String[] TOUR_BODIES = {
            "Continue jumps back into your last world or server. The list below opens everything else.",
            "Your account and live FPS. The links along the bottom include Share, and Tour to replay this walkthrough.",
            "Mods, keybinds, profiles, themes and search live here, along with every setting in the client.",
            "Updates and warnings from Vanta collect here, so nothing flashes past you.",
            "Switch between the Vanta, Vanta v1 and vanilla menus at any time.",
            ""};
    private AbstractButton tourNext, tourBack, tourSkip, memoryDismiss;
    private int tourStep = -1;
    /** Set when first-run setup should open on the next tick, before the tour. */
    private boolean setupPending;
    private int tourX, tourY, tourW, tourH;
    private List<String> tourLines = List.of();
    private final float[] tourRect = new float[4];
    private boolean tourRectReady;
    private boolean memoryWarning;
    private int memoryX, memoryY, memoryW, memoryH;
    private int narratorX, narratorY, narratorW, narratorH;
    private boolean notificationsOpen;
    private boolean styleOpen;
    private float popupProgress;
    private int layoutRevision = -1;
    private long lastFrame = System.nanoTime();
    private float u;
    private int panelX, panelY, panelW, panelH;
    private int cardX, cardY, cardW, cardH;
    private int leftX, leftW, accountY, linksY, accountH, linksH;
    private Tab tab;
    private int selected;
    private float segSlide;
    private List<Entry> entries = List.of();

    public VantaTitleUi(Screen screen) {
        this.screen = screen;
    }

    // ------------------------------------------------------------------ construction

    public void init(ScreenAccessor accessor) {
        current = this;
        u = Math.max(0.12f, Math.min(2.0f, Math.min(screen.height / 520.0f, screen.width / 820.0f)));
        AbstractButton realmsButton = null, optionsButton = null, quitButton = null;
        List<AbstractButton> extra = new ArrayList<>();
        for (GuiEventListener child : new ArrayList<>(screen.children())) {
            if (!(child instanceof AbstractButton button)) continue;
            String label = button.getMessage().getString();
            String key = label.toLowerCase(Locale.ROOT);
            if (key.contains("language") || key.contains("accessibility") || key.startsWith("copyright")
                    || key.contains("singleplayer") || key.contains("single player")
                    || key.contains("multiplayer")) {
                hide(button);
            } else if (key.contains("realms")) {
                realmsButton = button;
            } else if (key.startsWith("options")) {
                optionsButton = button;
            } else if (key.startsWith("quit")) {
                quitButton = button;
            } else if (!label.isBlank()) {
                extra.add(button);
            }
        }
        // Vanilla buttons draw nothing in this style; their labels are painted by render().
        tabRealms = adopt(realmsButton, "Realms");
        tabOptions = adopt(optionsButton, "Options");
        quit = adopt(quitButton, "Quit");
        for (AbstractButton button : extra) {
            String label = trimLabel(button.getMessage().getString());
            if (label.equalsIgnoreCase("mods")) {
                hide(button);
                continue;
            }
            // Vanilla's icon buttons (Friends) keep drawing their sprite behind a link label,
            // so hide them and let a plain link press them.
            if (button instanceof net.minecraft.client.gui.components.SpriteIconButton) {
                hide(button);
                links.add(add(accessor, label, () -> button.onPress(new net.minecraft.client.input.KeyEvent(0, 0, 0))));
                continue;
            }
            items.put(button, new Item(label));
            button.setMessage(Component.empty());
            links.add(button);
        }

        tabPlay = add(accessor, "Play", this::closePopups);
        discord = add(accessor, "Discord", this::openInvite);
        bell = add(accessor, "Notifications", this::toggleNotifications);
        modMenu = add(accessor, "Mods", this::openModMenu);
        modMenu.active = modMenuPresent();
        vantaMenu = add(accessor, "Vanta menu", () -> mc.gui.setScreen(new VantaSettingsScreen(screen)));
        styleToggle = add(accessor, "Menu style", this::toggleStyle);

        menuSingle = add(accessor, "Singleplayer", () -> { switchTab(Tab.SINGLEPLAYER); openAll(); });
        menuMulti = add(accessor, "Multiplayer", () -> { switchTab(Tab.MULTIPLAYER); openAll(); });

        links.add(0, add(accessor, "Share", () -> mc.gui.setScreen(new VantaWorldShareScreen(screen))));
        links.add(1, add(accessor, "Tour", this::startTour));
        links.add(2, add(accessor, "Accessibility", () -> mc.gui.setScreen(
                new AccessibilityOptionsScreen(screen, mc.options))));
        links.add(3, add(accessor, "Credits", () -> mc.gui.setScreen(new CreditsAndAttributionScreen(screen))));

        segSingle = add(accessor, "Singleplayer", () -> switchTab(Tab.SINGLEPLAYER));
        segMulti = add(accessor, "Multiplayer", () -> switchTab(Tab.MULTIPLAYER));
        play = add(accessor, "Play", this::launch);
        for (int i = 0; i < recent.length; i++) {
            int index = i;
            recent[i] = add(accessor, "Recent", () -> select(index));
        }
        all = add(accessor, "All", this::openAll);

        TitleStyle[] styles = TitleStyle.values();
        for (int i = 0; i < styles.length; i++) {
            TitleStyle style = styles[i];
            styleItems[i] = add(accessor, style.label(), () -> chooseStyle(style));
        }
        clear = add(accessor, "Clear", VantaNotificationManager::clearHistory);
        scrim = add(accessor, "", this::closePopups);
        // The first-launch narrator prompt replaces vanilla's accessibility onboarding screen.
        narratorOn = add(accessor, "Turn on", () -> answerNarrator(true));
        narratorOff = add(accessor, "Not now", () -> answerNarrator(false));
        narratorOn.setMessage(Component.literal("Turn on narrator"));
        narratorOff.setMessage(Component.literal("Leave narrator off"));
        tourNext = add(accessor, "Next", this::tourAdvance);
        tourBack = add(accessor, "Back", () -> goToTourStep(tourStep - 1));
        tourSkip = add(accessor, "Skip tour", this::endTour);
        memoryDismiss = add(accessor, "Dismiss", this::dismissMemoryWarning);
        VantaClientPreferences prefs = VantaClientPreferences.get();
        memoryWarning = !prefs.memoryWarningDismissed && maxMemoryMb() < MEMORY_LOW_MB;
        narratorOpen = !prefs.narratorPrompted;
        if (!narratorOpen && !prefs.setupDone) setupPending = true;
        else if (!narratorOpen && !prefs.tourSeen) tourStep = 0;
        name.vantaclient.client.gui.VantaSounds.startLobbyAmbience();
        if (narratorOpen || tourStep >= 0) popupProgress = 0.0f;

        tab = "MULTIPLAYER".equals(VantaClientPreferences.get().titleTab) ? Tab.MULTIPLAYER : Tab.SINGLEPLAYER;
        segSlide = tab == Tab.MULTIPLAYER ? 1.0f : 0.0f;
        loadWorlds();
        refreshEntries();
        layout();
    }

    private static void hide(AbstractButton button) {
        button.visible = false;
        button.active = false;
    }

    private AbstractButton adopt(AbstractButton button, String label) {
        if (button == null) return null;
        items.put(button, new Item(label));
        button.setMessage(Component.empty());
        return button;
    }

    private AbstractButton add(ScreenAccessor accessor, String label, Runnable action) {
        AbstractButton button = Button.builder(Component.empty(), b -> action.run())
                .bounds(0, 0, 10, 10).build();
        accessor.vanta$addRenderableWidget(button);
        items.put(button, new Item(label));
        return button;
    }

    private static String trimLabel(String label) {
        String value = label == null ? "" : label.strip();
        return value.endsWith("...") ? value.substring(0, value.length() - 3) : value;
    }

    // ------------------------------------------------------------------ data

    private void loadWorlds() {
        long now = System.currentTimeMillis();
        if (worldsLoading || (worlds != null && now - worldsLoadedAt < 5000L)) return;
        worldsLoading = true;
        try {
            var source = mc.getLevelSource();
            var candidates = source.findLevelCandidates();
            source.loadLevelSummaries(candidates).whenCompleteAsync((summaries, error) -> {
                worldsLoading = false;
                worldsLoadedAt = System.currentTimeMillis();
                if (error != null || summaries == null) {
                    worlds = List.of();
                } else {
                    List<LevelSummary> sorted = new ArrayList<>(summaries);
                    sorted.sort(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed());
                    worlds = sorted;
                }
                if (current != null) current.onDataChanged();
            }, mc);
        } catch (Exception error) {
            worldsLoading = false;
            worlds = List.of();
        }
    }

    private void onDataChanged() {
        refreshEntries();
        layout();
    }

    private void refreshEntries() {
        List<Entry> result = new ArrayList<>();
        if (tab == Tab.SINGLEPLAYER) {
            if (worlds != null) {
                for (LevelSummary world : worlds) {
                    result.add(new Entry(world.getLevelName(), world.getLevelId(), world, null));
                }
            }
        } else {
            try {
                ServerList list = new ServerList(mc);
                list.load();
                String preferred = VantaClientPreferences.get().lastServerIp;
                List<ServerData> servers = new ArrayList<>();
                for (int i = 0; i < list.size(); i++) servers.add(list.get(i));
                servers.sort(Comparator.comparing((ServerData d) -> !d.ip.equalsIgnoreCase(preferred)));
                if (pinger == null) pinger = new ServerStatusPinger();
                int pinged = 0;
                for (ServerData data : servers) {
                    String key = data.ip.toLowerCase(Locale.ROOT);
                    ServerData shown = PING_CACHE.get(key);
                    long started = PING_STARTED.getOrDefault(key, 0L);
                    if (shown == null || System.currentTimeMillis() - started > 60_000L) {
                        shown = data;
                        PING_CACHE.put(key, data);
                        PING_STARTED.put(key, System.currentTimeMillis());
                        if (pinged++ < 4) ping(data);
                    }
                    result.add(new Entry(shown.name, key, null, shown));
                }
            } catch (RuntimeException error) {
                // an unreadable server list simply leaves the card empty
            }
        }
        entries = result;
        if (selected >= entries.size()) selected = 0;
        if (scrim != null) layout();
    }

    private void ping(ServerData data) {
        try {
            pinger.pingServer(data, () -> {}, () -> {},
                    EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
        } catch (Exception error) {
            data.setState(ServerData.State.UNREACHABLE);
        }
    }

    /** Called from the client tick while the title screen is showing. */
    public static void tick() {
        if (current != null && current.setupPending && Minecraft.getInstance().gui.screen() == current.screen) {
            current.setupPending = false;
            Minecraft.getInstance().gui.setScreen(new name.vantaclient.client.gui.VantaSetupScreen(current.screen));
            return;
        }
        if (current != null && pinger != null && Minecraft.getInstance().gui.screen() == current.screen) {
            pinger.tick();
        }
    }

    public void dispose() {
        if (current == this) current = null;
    }

    // ------------------------------------------------------------------ layout

    private int s(float value) {
        return Math.round(value * u);
    }

    private void layout() {
        Vg.enter();
        try {
            layout0();
        } finally {
            Vg.exit();
        }
    }

    private void layout0() {
        int w = screen.width;
        int h = screen.height;
        int margin = s(28);
        int bottom = h - s(42);

        // Top bar.
        int icon = s(34);
        int gap = s(8);
        int top = s(20);
        int x = w - margin - icon;
        if (quit != null) {
            bounds(quit, x, top, icon, icon);
            x -= icon + gap + s(10);
        }
        AbstractButton[] row = {styleToggle, vantaMenu, modMenu, bell, discord};
        for (AbstractButton button : row) {
            bounds(button, x, top, icon, icon);
            x -= icon + gap;
        }
        // Hero column on the left: greeting, what to continue, then the main menu as a list.
        heroX = margin;
        heroW = s(420);
        heroY = top + icon + s(30);
        int playBtnY = heroY + s(92);
        bounds(play, heroX, playBtnY, s(176), s(44));
        int menuY = playBtnY + s(44) + s(22);
        menuRowH = s(32);
        int menuRows = 0;
        for (AbstractButton menuButton : new AbstractButton[]{menuSingle, menuMulti, tabRealms, tabOptions}) {
            if (menuButton == null) continue;
            bounds(menuButton, heroX - s(8), menuY + menuRows * menuRowH, s(230), menuRowH);
            menuRows++;
        }
        heroH = menuY + menuRows * menuRowH - heroY;
        tabPlay.visible = false;
        tabPlay.active = false;

        // Account chip bottom-left, shortcuts as quiet text along the bottom edge.
        leftX = margin;
        leftW = s(250);
        accountH = s(48);
        accountY = bottom - accountH;
        linksH = s(24);
        linksY = h - s(34);
        memoryH = memoryWarning ? s(58) : 0;
        memoryX = w - margin - s(256);
        memoryW = s(256);
        memoryY = bottom - (entries.isEmpty() ? s(88) : s(124)) - s(8) - memoryH;
        int dismissW = textWidth("Dismiss", 11, true) + s(16);
        bounds(memoryDismiss, memoryX + memoryW - s(10) - dismissW, memoryY + s(8), dismissW, s(24));
        memoryDismiss.visible = memoryWarning;
        memoryDismiss.active = memoryWarning;
        int linkTotal = 0;
        for (AbstractButton link : links) linkTotal += textWidth(items.get(link).label, 12, false) + s(24);
        int lx = (w - linkTotal) / 2;
        for (AbstractButton link : links) {
            int bw = textWidth(items.get(link).label, 12, false) + s(24);
            bounds(link, lx, linksY, bw, linksH);
            lx += bw;
        }

        // Recent card, bottom right.
        cardW = s(256);
        cardH = entries.isEmpty() ? s(88) : s(124);
        cardX = w - margin - cardW;
        cardY = bottom - cardH;
        int pad = s(12);
        int segW = (cardW - pad * 2) / 2;
        bounds(segSingle, cardX + pad, cardY + pad, segW, s(26));
        bounds(segMulti, cardX + pad + segW, cardY + pad, segW, s(26));
        int recentY = cardY + pad + s(26) + s(14);
        int tile = s(46);
        for (int i = 0; i < recent.length; i++) {
            bounds(recent[i], cardX + pad + i * (tile + s(8)), recentY, tile, tile);
            recent[i].visible = i < entries.size();
            recent[i].active = recent[i].visible;
        }
        bounds(all, cardX + cardW - pad - s(60), recentY + (tile - s(26)) / 2, s(60), s(26));
        all.visible = !entries.isEmpty();
        all.active = all.visible;

        // Popups hang under the icon row, right aligned with the last icon.
        panelY = top + icon + s(10);
        if (styleOpen) {
            panelW = s(196);
            panelH = TitleStyle.values().length * s(38) + s(12);
        } else {
            panelW = s(330);
            int rows = Math.max(1, Math.min(5, VantaNotificationManager.history().size()));
            panelH = s(46) + (VantaNotificationManager.history().isEmpty() ? s(92) : rows * s(56)) + s(6);
        }
        panelX = styleToggle.getX() + styleToggle.getWidth() - panelW;
        for (int i = 0; i < styleItems.length; i++) {
            bounds(styleItems[i], panelX + s(6), panelY + s(6) + i * s(38), panelW - s(12), s(38));
            styleItems[i].visible = styleOpen;
            styleItems[i].active = styleOpen;
        }
        bounds(clear, panelX + panelW - s(78), panelY + s(6), s(66), s(34));
        clear.visible = notificationsOpen && !VantaNotificationManager.history().isEmpty();
        clear.active = clear.visible;
        bounds(scrim, 0, 0, w, h);
        scrim.visible = styleOpen || notificationsOpen;
        scrim.active = scrim.visible;

        narratorW = Math.min(s(340), w - s(32));
        narratorH = s(196);
        narratorX = (w - narratorW) / 2;
        narratorY = (h - narratorH) / 2;
        int btnGap = s(10), btnW = (narratorW - s(40) - btnGap) / 2;
        bounds(narratorOn, narratorX + s(20), narratorY + narratorH - s(20) - s(40), btnW, s(40));
        bounds(narratorOff, narratorX + s(20) + btnW + btnGap, narratorY + narratorH - s(20) - s(40), btnW, s(40));
        for (AbstractButton button : new AbstractButton[]{narratorOn, narratorOff}) {
            button.visible = narratorOpen;
            button.active = narratorOpen;
        }
        layoutTour(w, h);
        boolean tourOn = tourStep >= 0;
        if (narratorOpen || tourOn) {
            // Modal: nothing behind the prompt or the tour takes clicks until it is dismissed.
            for (AbstractButton button : items.keySet()) {
                boolean own = narratorOpen ? (button == narratorOn || button == narratorOff)
                        : (button == tourNext || button == tourBack || button == tourSkip);
                if (!own) button.active = false;
            }
        }
    }

    private static int maxMemoryMb() {
        return (int) (Runtime.getRuntime().maxMemory() / (1024L * 1024L));
    }

    private void dismissMemoryWarning() {
        VantaClientPreferences.get().memoryWarningDismissed = true;
        VantaClientPreferences.save();
        memoryWarning = false;
        layout();
    }

    private static int[] rectOf(AbstractButton button) {
        return new int[]{button.getX(), button.getY(), button.getWidth(), button.getHeight()};
    }

    /** Screen rectangle the tour step points at, or null for a centred step. */
    private int[] tourTarget(int step) {
        return switch (step) {
            case 0 -> new int[]{heroX - s(8), heroY, heroW + s(8), heroH};
            case 1 -> new int[]{leftX, accountY, leftW, accountH};
            case 2 -> rectOf(vantaMenu);
            case 3 -> rectOf(bell);
            case 4 -> rectOf(styleToggle);
            default -> null;
        };
    }

    private String tourBody(int step) {
        if (step != TOUR_STEPS - 1) return TOUR_BODIES[step];
        String key = Keybinds.guiKey != null ? Keybinds.guiKey.getTranslatedKeyMessage().getString() : "M";
        return "Press " + key + " in a world to open the Vanta menu. You can change the key under Preferences.";
    }

    private List<String> wrap(String value, float size, int maxWidth) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : value.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && textWidth(next, size, false) > maxWidth) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(Math.max(lo, hi), v));
    }

    private void layoutTour(int w, int h) {
        boolean tourOn = tourStep >= 0;
        for (AbstractButton button : new AbstractButton[]{tourNext, tourSkip}) {
            button.visible = tourOn;
            button.active = tourOn;
        }
        tourBack.visible = tourOn && tourStep > 0;
        tourBack.active = tourBack.visible;
        if (!tourOn) return;
        String nextLabel = tourStep == TOUR_STEPS - 1 ? "Done" : "Next";
        items.put(tourNext, new Item(nextLabel));
        tourW = Math.min(s(320), w - s(32));
        tourLines = wrap(tourBody(tourStep), 13, tourW - s(40));
        int btnH = s(34);
        tourH = s(22) + s(26) + tourLines.size() * s(19) + s(16) + btnH + s(18);
        int[] target = tourTarget(tourStep);
        int gap = s(14), edge = s(16);
        if (target == null) {
            tourX = (w - tourW) / 2;
            tourY = (h - tourH) / 2;
        } else {
            tourX = clampInt(target[0] + target[2] / 2 - tourW / 2, edge, w - edge - tourW);
            if (target[1] + target[3] + gap + tourH <= h - edge) tourY = target[1] + target[3] + gap;
            else if (target[1] - gap - tourH >= edge) tourY = target[1] - gap - tourH;
            else {
                tourY = clampInt(target[1] + target[3] / 2 - tourH / 2, edge, h - edge - tourH);
                tourX = target[0] - gap - tourW >= edge ? target[0] - gap - tourW : target[0] + target[2] + gap;
            }
            if (!tourRectReady) {
                for (int i = 0; i < 4; i++) tourRect[i] = target[i];
                tourRectReady = true;
            }
        }
        int by = tourY + tourH - s(18) - btnH;
        int nextW = s(84), backW = s(70);
        bounds(tourNext, tourX + tourW - s(20) - nextW, by, nextW, btnH);
        bounds(tourBack, tourX + tourW - s(20) - nextW - s(8) - backW, by, backW, btnH);
        bounds(tourSkip, tourX + s(14), by, textWidth("Skip tour", 12, false) + s(12), btnH);
    }

    private void startTour() {
        notificationsOpen = false;
        styleOpen = false;
        goToTourStep(0);
    }

    /** Jumps the tour to a step; the replay link and the screenshot tests use it. */
    public static void showTourStep(int step) {
        if (current != null) current.goToTourStep(step);
    }

    private void goToTourStep(int step) {
        tourStep = Math.max(0, Math.min(TOUR_STEPS - 1, step));
        popupProgress = 0.0f;
        unlockInterface();
    }

    private void tourAdvance() {
        if (tourStep >= TOUR_STEPS - 1) endTour();
        else goToTourStep(tourStep + 1);
    }

    private void endTour() {
        tourStep = -1;
        tourRectReady = false;
        VantaClientPreferences.get().tourSeen = true;
        VantaClientPreferences.save();
        unlockInterface();
    }

    private void unlockInterface() {
        for (AbstractButton button : items.keySet()) button.active = true;
        modMenu.active = modMenuPresent();
        layout();
    }

    private void answerNarrator(boolean enable) {
        VantaClientPreferences preferences = VantaClientPreferences.get();
        preferences.narratorPrompted = true;
        VantaClientPreferences.save();
        if (enable) {
            mc.options.narrator().set(net.minecraft.client.NarratorStatus.ALL);
            mc.options.save();
        }
        narratorOpen = false;
        if (!preferences.setupDone) {
            setupPending = true;
        } else if (!preferences.tourSeen) {
            tourStep = 0;
            popupProgress = 0.0f;
        }
        unlockInterface();
    }

    private static void bounds(AbstractButton button, int x, int y, int w, int h) {
        if (button == null) return;
        button.setX(x);
        button.setY(y);
        button.setWidth(w);
        button.setHeight(h);
    }

    // ------------------------------------------------------------------ actions

    private void switchTab(Tab next) {
        if (tab == next) return;
        tab = next;
        selected = 0;
        VantaClientPreferences.get().titleTab = next.name();
        VantaClientPreferences.save();
        refreshEntries();
        layout();
    }

    private void select(int index) {
        if (index >= 0 && index < entries.size()) selected = index;
    }

    private void launch() {
        if (entries.isEmpty()) {
            openAll();
            return;
        }
        Entry entry = entries.get(Math.min(selected, entries.size() - 1));
        if (entry.world() != null) {
            if (!entry.world().primaryActionActive()) {
                openAll();
                return;
            }
            mc.createWorldOpenFlows().openWorld(entry.world().getLevelId(),
                    () -> mc.gui.setScreen(new TitleScreen()));
        } else if (entry.server() != null) {
            VantaClientPreferences.get().lastServerIp = entry.server().ip;
            VantaClientPreferences.save();
            ConnectScreen.startConnecting(screen, mc, ServerAddress.parseString(entry.server().ip),
                    entry.server(), false, null);
        }
    }

    private void openAll() {
        mc.gui.setScreen(tab == Tab.SINGLEPLAYER ? new SelectWorldScreen(screen) : new JoinMultiplayerScreen(screen));
    }

    private void openInvite() {
        try {
            com.mojang.blaze3d.Blaze3D.openUri(URI.create(DISCORD_INVITE));
        } catch (RuntimeException error) {
            VantaNotificationManager.error("Discord", "Could not open the invite link.");
        }
    }

    private static boolean modMenuPresent() {
        if (modMenuPresent == null) {
            try {
                Class.forName("com.terraformersmc.modmenu.gui.ModsScreen", false,
                        VantaTitleUi.class.getClassLoader());
                modMenuPresent = true;
            } catch (ClassNotFoundException | LinkageError error) {
                modMenuPresent = false;
            }
        }
        return modMenuPresent;
    }

    private void openModMenu() {
        try {
            Class<?> type = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
            mc.gui.setScreen((Screen) type.getConstructor(Screen.class).newInstance(screen));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            VantaNotificationManager.error("Mod Menu", "Mod Menu could not be opened.");
        }
    }

    private void toggleNotifications() {
        boolean open = !notificationsOpen;
        closePopups();
        notificationsOpen = open;
        if (open) VantaNotificationManager.markAllRead();
        popupProgress = 0.0f;
        layout();
    }

    private void toggleStyle() {
        boolean open = !styleOpen;
        closePopups();
        styleOpen = open;
        popupProgress = 0.0f;
        layout();
    }

    private void closePopups() {
        notificationsOpen = false;
        styleOpen = false;
        layout();
    }

    private void chooseStyle(TitleStyle style) {
        VantaClientPreferences preferences = VantaClientPreferences.get();
        if (preferences.titleStyle != style) {
            preferences.titleStyle = style;
            VantaClientPreferences.save();
            mc.gui.setScreen(new TitleScreen());
            return;
        }
        closePopups();
    }

    // ------------------------------------------------------------------ painting

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            render0(g, mouseX, mouseY);
        } finally {
            Vg.exit();
        }
    }

    private int lightX = -10_000, lightY = -10_000;

    private void render0(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        lightX = mouseX;
        lightY = mouseY;
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000.0f);
        lastFrame = now;
        boolean animationsEnabled = VantaClientPreferences.get().animations;
        float blend = animationsEnabled ? 1.0f - (float) Math.exp(-dt * 16.0f) : 1.0f;
        popupProgress += (1.0f - popupProgress) * blend;
        segSlide += ((tab == Tab.MULTIPLAYER ? 1.0f : 0.0f) - segSlide)
                * (animationsEnabled ? 1.0f - (float) Math.exp(-dt * 20.0f) : 1.0f);
        if (notificationsOpen && (layoutRevision != VantaNotificationManager.history().size())) {
            layoutRevision = VantaNotificationManager.history().size();
            layout();
        }

        VantaFonts.warmStep(g, mc.font, (float) mc.getWindow().getGuiScale());
        int w = screen.width;
        int h = screen.height;
        long elapsed = VantaLobbyScene.elapsedMillis();
        float intro = animationsEnabled ? ease(clamp01(elapsed / 380.0f)) : 1.0f;
        int accent = THEME.accent();

        for (Map.Entry<AbstractButton, Item> entry : items.entrySet()) {
            AbstractButton button = entry.getKey();
            Item item = entry.getValue();
            float target = button.active && button.visible && button.isHoveredOrFocused() ? 1.0f : 0.0f;
            item.hover += (target - item.hover) * blend;
            if (Math.abs(target - item.hover) < 0.01f) item.hover = target;
        }

        // Soft edge shading keeps text legible over any lobby scene without hiding it.
        if (Vg.surface()) {
            Vg.fillGradientRect(g, 0, h - s(260), w, h, VantaUiTheme.surface(0x000A0B0D), alpha(VantaUiTheme.surface(0xE00A0B0D), 0.8f * intro));
            Vg.fillGradientRect(g, 0, 0, w, s(110), alpha(VantaUiTheme.surface(0xD80A0B0D), intro), VantaUiTheme.surface(0x000A0B0D));
        } else {
            g.blit(RenderPipelines.GUI_TEXTURED, SCRIM_BOTTOM, 0, h - s(260), 0.0f, 0.0f,
                    w, s(260), 4, 128, 4, 128, alpha(0xFFFFFFFF, 0.8f * intro));
            g.blit(RenderPipelines.GUI_TEXTURED, SCRIM_TOP, 0, 0, 0.0f, 0.0f,
                    w, s(110), 4, 128, 4, 128, alpha(0xFFFFFFFF, intro));
        }

        g.blit(RenderPipelines.GUI_TEXTURED, SCRIM_LEFT, 0, 0, 0.0f, 0.0f, Math.min(w, s(560)), h,
                256, 4, 256, 4, alpha(0xFFFFFFFF, (MenuTheme.light() ? 0.55f : 0.85f) * intro));
        // A faint accent light behind the hero column ties the scene to the brand colour.
        Vg.light(g, 0, 0, w, h, 0, 0, h * 0.4f, w * 0.48f, 0, alpha(accent, (MenuTheme.light() ? 0.08f : 0.2f) * intro));
        VantaAmbience.render(g, w, h, elapsed, accent, intro, u, animationsEnabled);

        renderTopBar(g, intro, accent);
        float cards = animationsEnabled ? ease(clamp01((elapsed - 80) / 380.0f)) : 1.0f;
        int lift = Math.round((1.0f - cards) * s(16));
        renderHero(g, cards, accent);
        renderAccountChip(g, cards, lift, accent);
        if (memoryWarning) renderMemoryCard(g, cards, lift);
        renderRecentCard(g, cards, lift, accent);
        renderFooter(g, intro);
        renderNameTag(g, w, h, cards, accent);
        if (!styleOpen && !notificationsOpen && !narratorOpen && tourStep < 0) renderStats(g, w, intro);
        if (styleOpen || notificationsOpen) renderPopup(g, accent);
        if (narratorOpen) renderNarrator(g, accent);
        if (tourStep >= 0) renderTour(g, accent, blend);
    }

    private void renderMemoryCard(GuiGraphicsExtractor g, float a, int lift) {
        int y = memoryY + lift;
        card(g, memoryX, y, memoryW, memoryH, s(12), a);
        int dot = s(8);
        VantaUiTheme.fillSquircle(g, memoryX + s(14), y + s(16), dot, dot, dot / 2, alpha(WARN, a));
        String title = String.format(Locale.ROOT, "Low memory: %.1f GB", maxMemoryMb() / 1024.0);
        text(g, title, memoryX + s(30), y + s(20), 13, alpha(textBright(), a), true);
        text(g, fit("Allocate 4 GB or more in your launcher's Java settings.", 11, false, memoryW - s(30) - s(14)),
                memoryX + s(30), y + s(42), 11, alpha(textDim(), a), false);
        Item item = items.get(memoryDismiss);
        int color = mix(VantaUiTheme.surface(0xFF7D8AA0), textBright(), item.hover);
        text(g, "Dismiss", memoryDismiss.getX() + s(8), memoryDismiss.getY() + memoryDismiss.getHeight() / 2,
                11, alpha(color, a), true);
    }

    private void renderTour(GuiGraphicsExtractor g, int accent, float blend) {
        float p = ease(clamp01(popupProgress));
        int w = screen.width, h = screen.height;
        int dim = alpha(VantaUiTheme.surface(0xFF07080A), 0.62f * p);
        int[] target = tourTarget(tourStep);
        if (target == null) {
            Vg.fill(g, 0, 0, w, h, dim);
        } else {
            for (int i = 0; i < 4; i++) tourRect[i] += (target[i] - tourRect[i]) * blend;
            int pad = s(6);
            int rx = Math.round(tourRect[0]) - pad, ry = Math.round(tourRect[1]) - pad;
            int rw = Math.round(tourRect[2]) + pad * 2, rh = Math.round(tourRect[3]) + pad * 2;
            Vg.fill(g, 0, 0, w, Math.max(0, ry), dim);
            Vg.fill(g, 0, ry + rh, w, h, dim);
            Vg.fill(g, 0, ry, Math.max(0, rx), ry + rh, dim);
            Vg.fill(g, rx + rw, ry, w, ry + rh, dim);
            int radius = Math.min(s(18), Math.min(rw, rh) / 2);
            VantaUiTheme.outlineSquircle(g, rx - s(3), ry - s(3), rw + s(6), rh + s(6), radius + s(3),
                    alpha(accent, 0.35f * p));
            VantaUiTheme.outlineSquircle(g, rx, ry, rw, rh, radius, alpha(accent, p));
        }
        int slide = Math.round((1.0f - p) * s(8));
        int x = tourX, y = tourY + slide;
        VantaUiTheme.fillSquircle(g, x - s(1), y + s(5), tourW + s(2), tourH, s(14), alpha(0xFF000000, 0.22f * p));
        VantaUiTheme.fillSquircle(g, x, y, tourW, tourH, s(14), alpha(panel(), p));
        VantaUiTheme.outlineSquircle(g, x, y, tourW, tourH, s(14), alpha(panelEdge(), p));
        text(g, TOUR_TITLES[tourStep], x + s(20), y + s(32), 16, alpha(textBright(), p), true);
        String count = (tourStep + 1) + " of " + TOUR_STEPS;
        text(g, count, x + tourW - s(20) - textWidth(count, 11, false), y + s(32), 11,
                alpha(VantaUiTheme.surface(0xFF6B7789), p), false);
        for (int i = 0; i < tourLines.size(); i++) {
            text(g, tourLines.get(i), x + s(20), y + s(58) + i * s(19), 13, alpha(textDim(), p), false);
        }
        Item next = items.get(tourNext);
        VantaUiTheme.fillSquircle(g, tourNext.getX(), tourNext.getY() + slide, tourNext.getWidth(),
                tourNext.getHeight(), s(12), alpha(mix(accent, 0xFFFFFFFF, 0.14f * next.hover), p));
        text(g, next.label, tourNext.getX() + (tourNext.getWidth() - textWidth(next.label, 14, true)) / 2.0f,
                tourNext.getY() + slide + tourNext.getHeight() / 2, 14, alpha(0xFFFFFFFF, p), true);
        if (tourBack.visible) {
            Item back = items.get(tourBack);
            VantaUiTheme.fillSquircle(g, tourBack.getX(), tourBack.getY() + slide, tourBack.getWidth(),
                    tourBack.getHeight(), s(12),
                    alpha(mix(VantaUiTheme.surface(0x33FFFFFF), VantaUiTheme.surface(0x55FFFFFF), back.hover), p));
            text(g, "Back", tourBack.getX() + (tourBack.getWidth() - textWidth("Back", 14, true)) / 2.0f,
                    tourBack.getY() + slide + tourBack.getHeight() / 2, 14, alpha(textBright(), p), true);
        }
        Item skip = items.get(tourSkip);
        text(g, "Skip tour", tourSkip.getX() + s(6), tourSkip.getY() + slide + tourSkip.getHeight() / 2, 12,
                alpha(mix(VantaUiTheme.surface(0xFF7D8AA0), textBright(), skip.hover), p), false);
        for (AbstractButton button : new AbstractButton[]{tourNext, tourBack, tourSkip}) {
            if (button.visible && button.isFocused()) {
                VantaUiTheme.outlineSquircle(g, button.getX() - 1, button.getY() + slide - 1,
                        button.getWidth() + 2, button.getHeight() + 2, s(13), alpha(textBright(), 0.85f), 1);
            }
        }
    }

    private long statsAt;
    private String statsText = "";

    /** Clock, frame rate and memory, small and quiet in the top right. */
    private void renderStats(GuiGraphicsExtractor g, int w, float intro) {
        if (!VantaClientPreferences.get().lobbyStats) return;
        long now = System.currentTimeMillis();
        if (now - statsAt > 500L) {
            statsAt = now;
            Runtime rt = Runtime.getRuntime();
            long usedMb = (rt.totalMemory() - rt.freeMemory()) >> 20;
            statsText = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                    + "    " + mc.getFps() + " FPS    " + usedMb + " MB";
        }
        int tw = textWidth(statsText, 11.5f, false);
        text(g, statsText, w - s(30) - tw, s(66), 11.5f, alpha(VantaUiTheme.textMuted(), 0.9f * intro), false);
    }

    // The logo's centre lines in a 617-unit box: two bracket strokes and a dot, drawn as vectors
    // so the mark stays crisp and keeps its transparency at any size.
    private static final float[][] MARK_LEFT = {{-42, -201}, {-120, -201}, {-257, 0}, {-120, 201}, {-42, 201}};

    private static void drawVantaMark(GuiGraphicsExtractor g, float cx, float cy, float size, int argb) {
        float k = size / 617.0f;
        float thickness = 92.0f * k;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < MARK_LEFT.length; i++) {
                float px = cx - side * MARK_LEFT[i][0] * k;
                float py = cy + MARK_LEFT[i][1] * k;
                if (i > 0) {
                    float qx = cx - side * MARK_LEFT[i - 1][0] * k;
                    float qy = cy + MARK_LEFT[i - 1][1] * k;
                    Vg.line(g, qx, qy, px, py, thickness, argb);
                }
                Vg.disc(g, px, py, thickness / 2.0f, argb);
            }
        }
        Vg.disc(g, cx, cy, 102.0f * k, argb);
    }

    private float tagX = Float.NaN, tagY;

    /** A small pill over the character: accent dot and the player's name. */
    private void renderNameTag(GuiGraphicsExtractor g, int w, int h, float appear, int accent) {
        if (mc.getUser() == null || appear <= 0.01f) return;
        float[] head = VantaLobbyWorld.headScreenPosition(w, h);
        if (head == null) return;
        // Ease toward the target so the tag glides with the camera instead of jittering.
        if (Float.isNaN(tagX)) {
            tagX = head[0];
            tagY = head[1];
        } else {
            tagX += (head[0] - tagX) * 0.5f;
            tagY += (head[1] - tagY) * 0.5f;
        }
        String playerName = mc.getUser().getName();
        float size = 10.0f;
        int textW = textWidth(playerName, size, true);
        boolean icon = VantaClientPreferences.get().showVantaTagIcons;
        int padX = s(8), dot = icon ? s(13) : s(4), dotGap = s(6);
        int pillW = padX * 2 + dot + dotGap + textW;
        int pillH = s(17);
        int x = Math.round(tagX - pillW / 2.0f);
        int y = Math.round(tagY - pillH - s(4));
        float a = appear;
        Vg.roundRect(g, x, y, pillW, pillH, pillH / 2.0f,
                alpha(VantaUiTheme.surface(0xD20F1012), a));
        Vg.stroke(g, x, y, pillW, pillH, pillH / 2.0f, 1.2f, alpha(accent, 0.95f * a));
        if (icon) {
            drawVantaMark(g, x + padX + dot / 2.0f, y + pillH / 2.0f, dot, alpha(0xFFE8E6E0, a));
        } else {
            Vg.disc(g, x + padX + dot / 2.0f, y + pillH / 2.0f, dot / 2.0f,
                    alpha(accent, a));
        }
        text(g, playerName, x + padX + dot + dotGap, y + pillH / 2.0f, size,
                alpha(VantaUiTheme.textPrimary(), a), true);
    }

    private void renderNarrator(GuiGraphicsExtractor g, int accent) {
        float p = ease(clamp01(popupProgress));
        int slide = Math.round((1.0f - p) * s(10));
        Vg.fill(g, 0, 0, screen.width, screen.height,
                alpha(VantaUiTheme.surface(0xFF07080A), 0.46f * p));
        int x = narratorX, y = narratorY + slide;
        VantaUiTheme.fillSquircle(g, x - s(1), y + s(5), narratorW + s(2), narratorH, s(14), alpha(0xFF000000, 0.22f * p));
        VantaUiTheme.fillSquircle(g, x, y, narratorW, narratorH, s(14), alpha(panel(), p));
        VantaUiTheme.outlineSquircle(g, x, y, narratorW, narratorH, s(14), alpha(panelEdge(), p));
        text(g, "Narrator", x + s(24), y + s(34), 18, alpha(textBright(), p), true);
        text(g, "Read menus and chat aloud.", x + s(24), y + s(68), 13, alpha(textDim(), p), false);
        text(g, "You can change this later in Accessibility.", x + s(24), y + s(90), 13, alpha(textDim(), p), false);
        Item on = items.get(narratorOn);
        VantaUiTheme.fillSquircle(g, narratorOn.getX(), narratorOn.getY() + slide, narratorOn.getWidth(),
                narratorOn.getHeight(), s(12), alpha(mix(accent, 0xFFFFFFFF, 0.14f * on.hover), p));
        String yes = "Turn on";
        text(g, yes, narratorOn.getX() + (narratorOn.getWidth() - textWidth(yes, 14, true)) / 2.0f,
                narratorOn.getY() + slide + narratorOn.getHeight() / 2, 14, alpha(0xFFFFFFFF, p), true);
        Item off = items.get(narratorOff);
        VantaUiTheme.fillSquircle(g, narratorOff.getX(), narratorOff.getY() + slide, narratorOff.getWidth(),
                narratorOff.getHeight(), s(12),
                alpha(mix(VantaUiTheme.surface(0x33FFFFFF), VantaUiTheme.surface(0x55FFFFFF), off.hover), p));
        String no = "Not now";
        text(g, no, narratorOff.getX() + (narratorOff.getWidth() - textWidth(no, 14, true)) / 2.0f,
                narratorOff.getY() + slide + narratorOff.getHeight() / 2, 14, alpha(textBright(), p), true);
        for (AbstractButton button : new AbstractButton[]{narratorOn, narratorOff}) {
            if (button.isFocused()) {
                VantaUiTheme.outlineSquircle(g, button.getX() - 1, button.getY() + slide - 1,
                        button.getWidth() + 2, button.getHeight() + 2, s(13), alpha(textBright(), 0.85f), 1);
            }
        }
    }

    private void renderTopBar(GuiGraphicsExtractor g, float intro, int accent) {
        int x = s(30);
        int cy = s(20) + s(17);
        int mark = s(26);
        if (!Vg.texture(g, MARK, x, cy - mark / 2, mark, mark, intro)) {
            g.blit(RenderPipelines.GUI_TEXTURED, MARK, x, cy - mark / 2, 0.0f, 0.0f, mark, mark,
                    96, 96, 96, 96, alpha(0xFFFFFFFF, intro));
        }
        text(g, "Vanta", x + mark + s(10), cy, 18, alpha(textBright(), intro), true);

        drawIconButton(g, discord, ICON_CHAT, intro, accent, 0, false);
        drawIconButton(g, bell, ICON_BELL, intro, accent, VantaNotificationManager.unreadCount(),
                notificationsOpen);
        drawIconButton(g, modMenu, ICON_GRID, intro, accent, 0, false);
        drawIconButton(g, vantaMenu, MARK, intro, accent, 0, false);
        drawIconButton(g, styleToggle, ICON_CHEVRON, intro, accent, 0, styleOpen);
        if (quit != null) {
            int sepX = quit.getX() - s(9);
            Vg.fill(g, sepX, quit.getY() + s(7), sepX + 1, quit.getY() + quit.getHeight() - s(7),
                    alpha(VantaUiTheme.surface(0xFFFFFFFF), 0.12f * intro));
            drawIconButton(g, quit, ICON_CLOSE, intro, accent, 0, false);
        }
    }

    private void drawIconButton(GuiGraphicsExtractor g, AbstractButton button, Identifier icon, float intro,
                                int accent, int badge, boolean open) {
        Item item = items.get(button);
        float hover = Math.max(item.hover, open ? 1.0f : 0.0f);
        int x = button.getX(), y = button.getY(), size = button.getWidth();
        int fill = mix(VantaUiTheme.surface(0x52101113), VantaUiTheme.surface(0x992A2B2D), hover);
        VantaUiTheme.fillSquircle(g, x, y, size, size, s(11), alpha(fill, intro));
        VantaUiTheme.outlineSquircle(g, x, y, size, size, s(11),
                alpha(open ? accent : VantaUiTheme.surface(0xFFFFFFFF), (open ? 0.75f : 0.08f + 0.10f * hover) * intro));
        int glyph = s(icon == MARK ? 20 : 22);
        int tint;
        if (icon == MARK) {
            tint = alpha(VantaUiTheme.surface(0xFFFFFFFF), intro * (0.8f + 0.2f * hover));
        } else {
            tint = alpha(button.active ? mix(VantaUiTheme.surface(0xFFCECCC6), textBright(), hover) : VantaUiTheme.surface(0xFF545557), intro);
        }
        if (icon == MARK) {
            if (Vg.texture(g, MARK, x + (size - glyph) / 2, y + (size - glyph) / 2, glyph, glyph,
                    intro * (0.8f + 0.2f * hover))) {
                drawBadgeAndFocus(g, button, x, y, size, badge, open, intro, accent);
                return;
            }
        } else if (Vg.surface()) {
            name.vantaclient.client.gui.menu.MenuIcons.draw(g, vectorIcon(icon), x + (size - glyph) / 2,
                    y + (size - glyph) / 2, glyph, tint);
            drawBadgeAndFocus(g, button, x, y, size, badge, open, intro, accent);
            return;
        }
        int tex = icon == MARK ? 96 : 64;
        g.blit(RenderPipelines.GUI_TEXTURED, icon, x + (size - glyph) / 2, y + (size - glyph) / 2,
                0.0f, 0.0f, glyph, glyph, tex, tex, tex, tex, tint);
        drawBadgeAndFocus(g, button, x, y, size, badge, open, intro, accent);
    }

    private void drawBadgeAndFocus(GuiGraphicsExtractor g, AbstractButton button, int x, int y, int size, int badge,
                                   boolean open, float intro, int accent) {
        if (badge > 0 && !open) {
            int d = s(9);
            VantaUiTheme.fillSquircle(g, x + size - d - s(5), y + s(5), d, d, d / 2, alpha(accent, intro));
        }
        if (button.isFocused()) {
            VantaUiTheme.outlineSquircle(g, x - 1, y - 1, size + 2, size + 2, s(12), alpha(accent, 0.8f), 1);
        }
    }

    private static name.vantaclient.client.gui.menu.MenuIcons.Icon vectorIcon(Identifier icon) {
        if (icon == ICON_CHAT) return name.vantaclient.client.gui.menu.MenuIcons.Icon.CHAT;
        if (icon == ICON_BELL) return name.vantaclient.client.gui.menu.MenuIcons.Icon.BELL;
        if (icon == ICON_GRID) return name.vantaclient.client.gui.menu.MenuIcons.Icon.GRID;
        if (icon == ICON_CLOSE) return name.vantaclient.client.gui.menu.MenuIcons.Icon.CLOSE;
        if (icon == ICON_CHECK) return name.vantaclient.client.gui.menu.MenuIcons.Icon.CHECK;
        return name.vantaclient.client.gui.menu.MenuIcons.Icon.CHEVRON_DOWN;
    }

    private void card(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, float a) {
        depth(g, x, y, w, h, radius, a);
        VantaUiTheme.fillSquircle(g, x, y, w, h, radius, alpha(card(), a));
        VantaUiTheme.outlineSquircle(g, x, y, w, h, radius, alpha(cardEdge(), a));
        edgeLight(g, x, y, w, h, radius, a);
    }

    /** Soft shadow under a floating surface; a flat offset shape when vector drawing is unavailable. */
    private void depth(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, float a) {
        if (Vg.surface()) {
            Vg.glow(g, x, y + s(8), w, h - s(8), radius, s(34), alpha(0xFF000000, 0.6f * a));
        } else {
            VantaUiTheme.fillSquircle(g, x - s(1), y + s(4), w + s(2), h, radius,
                    alpha(VantaUiTheme.surface(0xFF000000), 0.22f * a));
        }
    }

    /** An accent catch-light along the top edge, and the cursor lighting whatever it passes. */
    private void edgeLight(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, float a) {
        int accent = THEME.accent();
        Vg.light(g, x, y, w, h, radius, x + w * 0.22f, y, w * 0.6f, 1.25f, alpha(accent, 0.85f * a));
        MenuTheme.cursorLight(g, x, y, w, h, radius, lightX, lightY, alpha(accent, a));
    }

    private long weekSecondsCache;
    private long weekSecondsAt;

    /** Time played over the last seven days, refreshed every couple of seconds. */
    private long weekSeconds() {
        long now = System.currentTimeMillis();
        if (now - weekSecondsAt > 2000L) {
            weekSecondsAt = now;
            weekSecondsCache = name.vantaclient.client.util.PlayTime.get().lastDaysTotal(java.time.LocalDate.now(), 7);
        }
        return weekSecondsCache;
    }

    private String greeting(String name) {
        int hour = java.time.LocalTime.now().getHour();
        String part = hour < 5 ? "Good night" : hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening";
        return name == null || name.isBlank() ? part : part + ", " + name;
    }

    private void renderAccountChip(GuiGraphicsExtractor g, float a, int lift, int accent) {
        int y = accountY + lift;
        int head = s(32);
        int hx = leftX + s(10), hy = y + (accountH - head) / 2;
        Vg.hole(g, hx, hy, head, head);
        card(g, leftX, y, leftW, accountH, s(12), a);
        Vg.clearHole();
        String name = mc.getUser() != null ? mc.getUser().getName() : "";
        drawHead(g, hx, hy, head);
        if (!name.isBlank()) {
            text(g, fit(name, 14, true, leftW - head - s(96)), hx + head + s(12), y + accountH / 2 - s(8), 14,
                    alpha(textBright(), a), true);
            text(g, "Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().id(),
                    hx + head + s(12), y + accountH / 2 + s(9), 11, alpha(textDim(), a), false);
        }
        int fps = Math.max(0, mc.getFps());
        int dot = s(7);
        int fpsColor = fps >= 60 ? GOOD : fps >= 30 ? WARN : BAD;
        String fpsLabel = fps + " FPS";
        int fw = textWidth(fpsLabel, 11, true);
        int fx = leftX + leftW - s(14) - fw;
        text(g, fpsLabel, fx, y + accountH / 2, 11, alpha(VantaUiTheme.surface(0xFFCECCC6), a), true);
        VantaUiTheme.fillSquircle(g, fx - dot - s(7), y + accountH / 2 - dot / 2, dot, dot, dot / 2, alpha(fpsColor, a));

        for (AbstractButton button : links) {
            Item item = items.get(button);
            int color = mix(VantaUiTheme.surface(0xFF9AA6BA), textBright(), item.hover);
            String label = item.label;
            int tw = textWidth(label, 12, false);
            text(g, label, button.getX() + (button.getWidth() - tw) / 2.0f,
                    button.getY() + button.getHeight() / 2, 12, alpha(color, a), false);
            if (item.hover > 0.01f) {
                VantaUiTheme.fillSquircle(g, button.getX() + (button.getWidth() - tw) / 2,
                        button.getY() + button.getHeight() - s(3), tw, Math.max(1, s(1)), 0,
                        alpha(accent, item.hover * a));
            }
            if (button.isFocused()) {
                VantaUiTheme.outlineSquircle(g, button.getX(), button.getY(), button.getWidth(),
                        button.getHeight(), s(8), alpha(textBright(), 0.8f));
            }
        }
    }

    private void drawHead(GuiGraphicsExtractor g, int x, int y, int size) {
        if (mc.getUser() == null) return;
        try {
            UUID id = mc.getUser().getProfileId();
            if (id == null) return;
            if (!id.equals(cachedProfileId) || cachedSkin == null) {
                cachedProfileId = id;
                GameProfile profile = mc.getGameProfile() != null
                        ? mc.getGameProfile() : new GameProfile(id, mc.getUser().getName());
                cachedSkin = mc.getSkinManager().createLookup(profile, false);
            }
            PlayerSkin skin = cachedSkin.get();
            if (skin != null) PlayerFaceExtractor.extractRenderState(g, skin, x, y, size);
        } catch (RuntimeException error) {
            cachedSkin = null;
        }
    }

    private Entry currentEntry() {
        return entries.isEmpty() ? null : entries.get(Math.min(selected, entries.size() - 1));
    }

    private void renderHero(GuiGraphicsExtractor g, float a, int accent) {
        int x = heroX, y = heroY;
        String who = mc.getUser() != null ? mc.getUser().getName() : "";
        String hello = greeting(who);
        text(g, hello, x, y + s(8), 12, alpha(textDim(), a), false);
        long weekSeconds = weekSeconds();
        if (weekSeconds >= 60L) {
            String played = name.vantaclient.client.util.PlayTime.format(weekSeconds) + " played this week";
            int helloWidth = textWidth(hello, 12, false);
            int playedWidth = textWidth(played, 12, false);
            if (helloWidth + s(16) + playedWidth <= heroW) {
                text(g, played, x + helloWidth + s(16), y + s(8), 12, alpha(textDim(), a), false);
            }
        }
        Entry entry = currentEntry();
        boolean waiting = tab == Tab.SINGLEPLAYER && worlds == null;
        String title = entry != null ? entry.title()
                : waiting ? "Loading worlds" : tab == Tab.SINGLEPLAYER ? "Start your first world" : "Add a server";
        text(g, fit(title, 36, true, heroW), x, y + s(42), 36, alpha(textBright(), a), true);
        if (entry != null) renderSubtitle(g, entry, x, y + s(72), heroW, a);
        else text(g, tab == Tab.SINGLEPLAYER ? "Nothing to continue yet" : "Servers you add show up here",
                x, y + s(72), 13, alpha(textDim(), a), false);

        Item playItem = items.get(play);
        int playY = play.getY();
        int btnColor = mix(accent, 0xFFFFFFFF, 0.14f * playItem.hover);
        VantaAmbience.glow(g, play.getX() + play.getWidth() / 2, playY + play.getHeight() / 2 + s(4),
                Math.round(play.getWidth() * 0.7f), accent, (0.12f + 0.16f * playItem.hover) * a);
        Vg.glow(g, play.getX(), playY + s(4), play.getWidth(), play.getHeight() - s(4), s(10), s(30),
                alpha(accent, (0.55f + 0.35f * playItem.hover) * a));
        VantaUiTheme.fillSquircleGradient(g, play.getX(), playY, play.getWidth(), play.getHeight(), s(10),
                alpha(mix(btnColor, 0xFFFFFFFF, 0.12f), a), alpha(mix(btnColor, 0xFF000000, 0.18f), a));
        Vg.light(g, play.getX(), playY, play.getWidth(), play.getHeight(), s(10),
                play.getX() + play.getWidth() / 2.0f, playY, play.getWidth() * 0.6f, 1.25f, alpha(0xFFFFFFFF, 0.7f * a));
        if (VantaClientPreferences.get().animations) {
            VantaAmbience.sheen(g, play.getX(), playY, play.getWidth(), play.getHeight(),
                    VantaLobbyScene.elapsedMillis(), playItem.hover * a);
        }
        String label = entries.isEmpty() ? (tab == Tab.SINGLEPLAYER ? "Create world" : "Add server") : "Continue";
        int lw = textWidth(label, 16, true);
        text(g, label, play.getX() + (play.getWidth() - lw) / 2.0f, playY + play.getHeight() / 2, 16,
                alpha(0xFFFFFFFF, a), true);
        if (play.isFocused()) {
            VantaUiTheme.outlineSquircle(g, play.getX() - 1, playY - 1, play.getWidth() + 2, play.getHeight() + 2,
                    s(11), alpha(textBright(), 0.85f), 1);
        }

        // Main menu list.
        int sepY = play.getY() + play.getHeight() + s(13);
        Vg.fill(g, heroX, sepY, heroX + s(40), sepY + 1,
                alpha(VantaUiTheme.surface(0xFFFFFFFF), 0.18f * a));
        for (AbstractButton button : new AbstractButton[]{menuSingle, menuMulti, tabRealms, tabOptions}) {
            if (button == null) continue;
            Item item = items.get(button);
            int color = mix(VantaUiTheme.surface(0xFFCFCDC7), textBright(), item.hover);
            int cy = button.getY() + button.getHeight() / 2;
            int bar = Math.round(s(18) * item.hover);
            if (bar > 0) {
                VantaUiTheme.fillSquircle(g, heroX - s(8), cy - bar / 2, Math.max(2, s(3)), bar, 1, alpha(accent, a));
            }
            text(g, item.label, heroX + Math.round(s(6) * item.hover), cy, 16, alpha(color, a), true);
            if (button.isFocused()) {
                VantaUiTheme.outlineSquircle(g, button.getX(), button.getY() + s(2), s(190),
                        button.getHeight() - s(4), s(10), alpha(accent, 0.7f));
            }
        }
    }

    private void renderRecentCard(GuiGraphicsExtractor g, float a, int lift, int accent) {
        int x = cardX, y = cardY + lift;
        depth(g, x, y, cardW, cardH, s(14), a);
        VantaUiTheme.fillSquircle(g, x, y, cardW, cardH, s(14), alpha(card(), a));
        VantaUiTheme.outlineSquircle(g, x, y, cardW, cardH, s(14), alpha(cardEdge(), a));
        edgeLight(g, x, y, cardW, cardH, s(14), a);
        int pad = s(12);
        for (AbstractButton seg : new AbstractButton[]{segSingle, segMulti}) {
            Item item = items.get(seg);
            boolean active = (seg == segSingle) == (tab == Tab.SINGLEPLAYER);
            int color = active ? textBright() : mix(VantaUiTheme.surface(0xFF8D99AD), textBright(), item.hover);
            String label = seg == segSingle ? "Worlds" : "Servers";
            int tw = textWidth(label, 13, true);
            int tx = seg.getX() + (seg.getWidth() - tw) / 2;
            text(g, label, tx, seg.getY() + seg.getHeight() / 2, 13, alpha(color, a), true);
            if (active) {
                VantaUiTheme.fillSquircle(g, tx, seg.getY() + seg.getHeight() - s(1), tw, Math.max(2, s(2)), 1, alpha(accent, a));
            }
            if (seg.isFocused()) {
                VantaUiTheme.outlineSquircle(g, seg.getX(), seg.getY(), seg.getWidth(), seg.getHeight(),
                        s(10), alpha(textBright(), 0.8f));
            }
        }
        Vg.fill(g, x + pad, y + pad + s(28), x + cardW - pad, y + pad + s(28) + 1,
                alpha(VantaUiTheme.surface(0xFFFFFFFF), 0.07f * a));
        if (entries.isEmpty()) {
            boolean waiting = tab == Tab.SINGLEPLAYER && worlds == null;
            text(g, waiting ? "Loading worlds" : tab == Tab.SINGLEPLAYER ? "No worlds yet" : "No servers yet",
                    x + pad, y + pad + s(54), 13, alpha(textDim(), a), false);
            return;
        }
        int rowY = recent[0].getY();
        for (int i = 0; i < recent.length; i++) {
            if (!recent[i].visible) continue;
            Item item = items.get(recent[i]);
            boolean isSelected = i == Math.min(selected, entries.size() - 1);
            drawTile(g, recent[i].getX(), rowY, recent[i].getWidth(), entries.get(i), a, accent, s(12), false);
            VantaUiTheme.outlineSquircle(g, recent[i].getX() - 2, rowY - 2, recent[i].getWidth() + 4,
                    recent[i].getHeight() + 4, s(14),
                    alpha(isSelected ? accent : VantaUiTheme.surface(0xFFFFFFFF), (isSelected ? 0.95f : 0.20f * item.hover) * a), 1);
        }
        Item allItem = items.get(all);
        int count = tab == Tab.SINGLEPLAYER ? (worlds == null ? 0 : worlds.size()) : entries.size();
        String allLabel = "All " + count;
        VantaUiTheme.fillSquircle(g, all.getX(), all.getY(), all.getWidth(), all.getHeight(), s(10),
                alpha(mix(VantaUiTheme.surface(0x33FFFFFF), VantaUiTheme.surface(0x55FFFFFF), allItem.hover), a));
        int aw = textWidth(allLabel, 12, true);
        text(g, allLabel, all.getX() + (all.getWidth() - aw) / 2.0f, all.getY() + all.getHeight() / 2, 12,
                alpha(textBright(), a), true);
    }

    private void renderSubtitle(GuiGraphicsExtractor g, Entry entry, int x, int y, int maxW, float a) {
        if (entry.world() != null) {
            text(g, "Played " + ago(System.currentTimeMillis() - entry.world().getLastPlayed()), x, y, 12,
                    alpha(textDim(), a), false);
            return;
        }
        ServerData data = entry.server();
        ServerData.State state = data.state();
        int dotColor;
        String detail;
        switch (state) {
            case SUCCESSFUL -> {
                dotColor = GOOD;
                String online = data.players != null ? String.format(Locale.ROOT, "%,d online", data.players.online()) : "Online";
                detail = online + "   " + data.ping + " ms";
            }
            case UNREACHABLE -> {
                dotColor = BAD;
                detail = "Offline";
            }
            case INCOMPATIBLE -> {
                dotColor = WARN;
                detail = "Incompatible";
            }
            default -> {
                dotColor = VantaUiTheme.surface(0xFF6B7789);
                detail = "Checking";
            }
        }
        int dot = s(8);
        VantaUiTheme.fillSquircle(g, x, y - dot / 2, dot, dot, dot / 2, alpha(dotColor, a));
        text(g, fit(detail, 12, false, maxW - dot - s(8)), x + dot + s(8), y, 12, alpha(VantaUiTheme.surface(0xFFCECCC6), a), false);
    }

    private void drawTile(GuiGraphicsExtractor g, int x, int y, int size, Entry entry, float a, int accent, int radius,
                          boolean large) {
        byte[] serverIcon = entry == null || entry.server() == null ? null : entry.server().getIconBytes();
        if (serverIcon != null && serverIcon.length > 0 && Vg.surface()) {
            Vg.imagePng(g, "server:" + entry.key() + ":" + java.util.Arrays.hashCode(serverIcon),
                    serverIcon, x, y, size, size);
            VantaUiTheme.outlineSquircle(g, x, y, size, size, radius, alpha(VantaUiTheme.surface(0x33FFFFFF), a));
            return;
        }
        int seed = entry == null ? 0 : entry.title().hashCode();
        float hue = ((seed & VantaUiTheme.surface(0x7FFFFFFF)) % 360) / 360.0f;
        int base = entry == null ? VantaUiTheme.surface(0xFF232426) : java.awt.Color.HSBtoRGB(hue, 0.42f, 0.62f) | VantaUiTheme.surface(0xFF000000);
        int shade = mix(base, VantaUiTheme.surface(0xFF08090B), 0.45f);
        VantaUiTheme.fillSquircle(g, x, y, size, size, radius, alpha(shade, a));
        VantaUiTheme.fillSquircle(g, x + 1, y + 1, size - 2, size - 2, Math.max(1, radius - 1),
                alpha(mix(base, VantaUiTheme.surface(0xFF101113), 0.35f), a));
        String letter = entry == null || entry.title().isBlank() ? "+" : entry.title().substring(0, 1).toUpperCase(Locale.ROOT);
        float fontSize = large ? 26 : 14;
        int lw = textWidth(letter, fontSize, true);
        text(g, letter, x + (size - lw) / 2.0f, y + size / 2, fontSize, alpha(0xFFFFFFFF, a), true);
    }

    private void renderFooter(GuiGraphicsExtractor g, float intro) {
        String legal = "Copyright Mojang AB. Do not distribute!";
        int lw = textWidth(legal, 10, false);
        text(g, legal, screen.width - s(28) - lw, screen.height - s(22), 10, alpha(VantaUiTheme.surface(0xFF8A96AB), intro), false);
        text(g, "Vanta Client", s(28), screen.height - s(22), 10, alpha(VantaUiTheme.surface(0xFF8A96AB), intro), false);
    }

    private void renderPopup(GuiGraphicsExtractor g, int accent) {
        float p = ease(clamp01(popupProgress));
        int slide = Math.round((1.0f - p) * -s(8));
        int x = panelX;
        int y = panelY + slide;
        VantaUiTheme.fillSquircle(g, x, y, panelW, panelH, s(14), alpha(panel(), p));
        VantaUiTheme.outlineSquircle(g, x, y, panelW, panelH, s(14), alpha(panelEdge(), p));

        if (styleOpen) {
            TitleStyle current = VantaClientPreferences.get().titleStyle;
            TitleStyle[] styles = TitleStyle.values();
            for (int i = 0; i < styles.length; i++) {
                AbstractButton button = styleItems[i];
                Item item = items.get(button);
                int by = button.getY() + slide;
                if (item.hover > 0.01f) {
                    VantaUiTheme.fillSquircle(g, button.getX(), by, button.getWidth(), button.getHeight(),
                            s(9), alpha(VantaUiTheme.surface(0xFFFFFFFF), 0.07f * item.hover * p));
                }
                boolean active = styles[i] == current;
                int color = active ? textBright() : mix(VantaUiTheme.surface(0xFFB7B5AF), textBright(), item.hover);
                text(g, styles[i].label(), button.getX() + s(14), by + button.getHeight() / 2,
                        14, alpha(color, p), active);
                if (active) {
                    int check = s(16);
                    if (Vg.surface()) {
                        name.vantaclient.client.gui.menu.MenuIcons.draw(g,
                                name.vantaclient.client.gui.menu.MenuIcons.Icon.CHECK,
                                button.getX() + button.getWidth() - check - s(12),
                                by + (button.getHeight() - check) / 2, check, alpha(accent, p));
                    } else g.blit(RenderPipelines.GUI_TEXTURED, ICON_CHECK,
                            button.getX() + button.getWidth() - check - s(12),
                            by + (button.getHeight() - check) / 2, 0.0f, 0.0f, check, check,
                            64, 64, 64, 64, alpha(accent, p));
                }
            }
            return;
        }

        text(g, "Notifications", x + s(18), y + s(23), 15, alpha(textBright(), p), true);
        if (clear.visible) {
            Item item = items.get(clear);
            int cc = mix(VantaUiTheme.surface(0xFF7D8AA0), textBright(), item.hover);
            int tw = textWidth("Clear", 12, false);
            text(g, "Clear", clear.getX() + clear.getWidth() - tw - s(6), y + s(23), 12, alpha(cc, p), false);
        }
        List<VantaNotificationManager.HistoryItem> history = VantaNotificationManager.history();
        int ly = y + s(46);
        Vg.fill(g, x + s(18), ly - 1, x + panelW - s(18), ly, alpha(VantaUiTheme.surface(0xFFFFFFFF), 0.06f * p));
        if (history.isEmpty()) {
            text(g, "Nothing new", x + s(18), ly + s(30), 14, alpha(VantaUiTheme.surface(0xFFD2D0CA), p), true);
            text(g, "Downloads, profiles and sharing", x + s(18), ly + s(52), 12, alpha(VantaUiTheme.surface(0xFF6B7789), p), false);
            text(g, "updates will show up here.", x + s(18), ly + s(68), 12, alpha(VantaUiTheme.surface(0xFF6B7789), p), false);
            return;
        }
        long now = System.currentTimeMillis();
        int rows = Math.min(5, history.size());
        for (int i = 0; i < rows; i++) {
            VantaNotificationManager.HistoryItem n = history.get(i);
            int ry = ly + i * s(56);
            int dot = s(8);
            VantaUiTheme.fillSquircle(g, x + s(18), ry + s(22), dot, dot, dot / 2, alpha(typeColor(n.type()), p));
            int tx = x + s(36);
            int maxW = panelW - s(36) - s(70);
            text(g, fit(n.title(), 14, true, maxW), tx, ry + s(19), 14, alpha(textBright(), p), true);
            text(g, fit(n.message(), 12, false, panelW - s(36) - s(18)), tx, ry + s(39), 12,
                    alpha(VantaUiTheme.surface(0xFF8793A6), p), false);
            String ago = ago(now - n.wallClockMillis());
            text(g, ago, x + panelW - s(18) - textWidth(ago, 11, false), ry + s(19), 11,
                    alpha(VantaUiTheme.surface(0xFF606163), p), false);
        }
    }

    // ------------------------------------------------------------------ helpers

    private void text(GuiGraphicsExtractor g, String value, float x, float centerY, float size, int color,
                      boolean medium) {
        if ((color >>> 24) == 0) return;
        VantaText.draw(g, value, x, centerY, size * u, color,
                medium ? VantaText.Weight.MEDIUM : VantaText.Weight.REGULAR);
    }

    private int textWidth(String value, float size, boolean medium) {
        return VantaText.width(value, size * u, medium ? VantaText.Weight.MEDIUM : VantaText.Weight.REGULAR);
    }

    /** Styled components are immutable and reused every frame instead of being rebuilt per draw. */
    private static Component component(String value, boolean medium) {
        Map<String, Component> cache = medium ? MEDIUM_COMPONENTS : REGULAR_COMPONENTS;
        Component component = cache.get(value);
        if (component == null) {
            component = Component.literal(value).withStyle(st -> st.withFont(medium ? MEDIUM : REGULAR));
            if (cache.size() > 512) cache.clear();
            cache.put(value, component);
        }
        return component;
    }

    private String fit(String value, float size, boolean medium, int maxWidth) {
        if (textWidth(value, size, medium) <= maxWidth) return value;
        String cut = value;
        while (cut.length() > 1 && textWidth(cut + "…", size, medium) > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut.stripTrailing() + "…";
    }

    private static int typeColor(VantaNotificationManager.Type type) {
        return switch (type) {
            case SUCCESS -> GOOD;
            case WARNING -> WARN;
            case ERROR -> BAD;
            default -> 0xFF5B9BFF;
        };
    }

    private static String ago(long millis) {
        long seconds = Math.max(0, millis / 1000);
        if (seconds < 45) return "now";
        long minutes = seconds / 60;
        if (minutes < 60) return Math.max(1, minutes) + "m ago";
        long hours = minutes / 60;
        if (hours < 24) return hours + "h ago";
        long days = hours / 24;
        return days == 1 ? "yesterday" : days + " days ago";
    }

    private static int alpha(int color, float factor) {
        int a = Math.round(((color >>> 24) & 0xFF) * clamp01(factor));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private static int mix(int from, int to, float t) {
        t = clamp01(t);
        int a = Math.round(((from >>> 24) & 0xFF) * (1 - t) + ((to >>> 24) & 0xFF) * t);
        int r = Math.round(((from >> 16) & 0xFF) * (1 - t) + ((to >> 16) & 0xFF) * t);
        int gr = Math.round(((from >> 8) & 0xFF) * (1 - t) + ((to >> 8) & 0xFF) * t);
        int b = Math.round((from & 0xFF) * (1 - t) + (to & 0xFF) * t);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    private static float clamp01(float v) {
        return v < 0 ? 0 : Math.min(v, 1);
    }

    private static float ease(float v) {
        float inv = 1.0f - v;
        return 1.0f - inv * inv * inv;
    }

    private static FontDescription font(String name) {
        return new FontDescription.Resource(Identifier.fromNamespaceAndPath("vanta", name));
    }

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath("vanta", "textures/gui/title/" + name + ".png");
    }
}
