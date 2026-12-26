package name.vantaclient.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import name.vantaclient.client.platform.ClientPlatform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Persistent presentation preferences for the Vanta Client interface. */
public final class VantaClientPreferences {
    public enum TitleStyle {
        LOBBY("Vanta"), CLASSIC("Vanta v1"), VANILLA("Vanilla");

        private final String label;
        TitleStyle(String label) { this.label = label; }
        public String label() { return label; }

        public static TitleStyle fromLabel(String label) {
            for (TitleStyle style : values()) if (style.label.equals(label)) return style;
            return LOBBY;
        }
    }

    public enum Accent {
        BLUE(0xFF0F6BFF),
        VIOLET(0xFF9A7BFF),
        EMERALD(0xFF45D6A0),
        CYAN(0xFF48C9E8);

        private final int color;
        Accent(int color) { this.color = color; }
        public int color() { return color; }
    }

    /** Normalized screen position and scale for a movable vanilla HUD component. */
    public static final class HudPosition {
        public float x;
        public float y;
        public float scale = 1.0f;

        public HudPosition() {}

        public HudPosition(float x, float y, float scale) {
            this.x = x;
            this.y = y;
            this.scale = scale;
        }
    }

    public static final String DEFAULT_REMOTE_RELAY_ENDPOINT = "https://vanta-relay.hugohakonen.workers.dev";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path file() {
        return ClientPlatform.configDirectory().resolve("vanta-client.json");
    }
    private static VantaClientPreferences instance;

    public Accent accent = Accent.BLUE;
    public boolean animations = true;
    /** Soft click and toggle sounds in the Vanta menus. */
    public boolean uiSounds = true;
    /** Quiet looping ambience on the title screen. */
    public boolean lobbyAmbience = true;
    public boolean lobbyStats = true;
    public boolean vantaServerList = true;
    public boolean vantaWorldList = true;
    public boolean vantaOptionScreens = true;
    public boolean vantaStatsScreen = true;
    public boolean vantaWidgets = true;
    public boolean lobbyBehindMenus = true;
    public boolean showVantaTagIcons = true;
    public boolean shareVantaPresence = true;
    public String presenceEndpoint = "";
    public String lobbyPose = "Standing";
    public String worldSort = "Last played";
    public boolean menuBlur = true;
    public int menuBlurStrength = 5;
    public boolean serverCompact = false;
    public String serverSort = "Saved order";
    /** Folder a server belongs to, keyed by normalized address. Servers without an entry have no folder. */
    public Map<String, String> serverFolders = new HashMap<>();
    /** Folder names in the order the player arranged them, including empty folders. */
    public java.util.List<String> serverFolderOrder = new java.util.ArrayList<>();
    /** Time each server was last joined, keyed by normalized address. */
    public Map<String, Long> serverLastJoined = new HashMap<>();
    /** Folder shown in the multiplayer list; empty shows every folder, grouped. */
    public String serverFolderFilter = "";
    public float lobbySpin = 0.0f;
    public float lobbyZoom = 0.0f;
    public boolean compactMode = false;
    public boolean showDescriptions = true;
    public boolean hudSnapToGrid = true;
    public boolean hudShowGrid = true;
    public int hudGridSize = 16;
    public double uiScale = 1.0;
    public double panelOpacity = 0.85;
    /** Light colour scheme for the menu; dark is the default. */
    public boolean lightMode = false;
    /** Configured HTTPS origin for remote world sharing; authentication tokens are never persisted. */
    public String remoteRelayEndpoint = DEFAULT_REMOTE_RELAY_ENDPOINT;
    /** Restrict WebRTC ICE to TURN relay candidates to avoid exposing the peer's home IP. */
    public boolean remoteMaximumIpPrivacy = false;
    /** Approved Minecraft profile UUIDs, keyed by the normalized save-root path. */
    public Map<String, Set<String>> remoteWorldWhitelists = new HashMap<>();
    public Set<String> favoriteMods = new HashSet<>();
    /** Id of the profile last applied from the Profiles page, or empty. */
    public String activeProfile = "";
    /** Mods page layout: true shows rows instead of the card grid. */
    public boolean modsListView = false;
    /** Which title screen to show; LOBBY is the default Vanta menu. */
    public TitleStyle titleStyle = TitleStyle.LOBBY;
    /** Last tab of the title screen play card: SINGLEPLAYER or MULTIPLAYER. */
    public String titleTab = "SINGLEPLAYER";
    /** True once the first-launch narrator prompt on the title screen has been answered. */
    public boolean narratorPrompted = false;
    /** True once the guided tour of the title screen has been finished or skipped. */
    public boolean tourSeen = false;
    /** HUD editor library: minimized to a button, and where it was last left (GUI units, -1 = default). */
    public boolean hudLibraryCollapsed = false;
    public int hudLibraryX = -1;
    public int hudLibraryY = -1;
    /** True once the first-run setup has been finished or skipped. Existing installs count as done. */
    public boolean setupDone = false;
    /** True once the in-game reminder of the menu key has been shown. */
    public boolean menuHintShown = false;
    /** True when the player turned memory advice notifications off. */
    public boolean memoryAdviceMuted = false;
    /** Wall-clock time of the last memory advice notification; 0 when none was shown. */
    public long memoryAdviceLastNotice = 0L;
    /** When the low-frame-rate suggestion was last shown. */
    public long fpsAdviceLastNotice = 0L;
    /** True once the low-memory notice on the title screen has been dismissed. */
    public boolean memoryWarningDismissed = false;
    /** Time of day in the lobby: Auto follows the wall clock, or Morning, Noon, Sunset, Night. */
    public String lobbyTime = "Auto";
    /** Address of the server last joined from the title screen play card. */
    public String lastServerIp = "";
    public Map<String, HudPosition> vanillaHudPositions = new HashMap<>();
    /** Saved position and scale of HUDs registered through the API, keyed by background ID. */
    public Map<String, HudPosition> apiHudPositions = new HashMap<>();
    /** Enabled background keys are stored sparsely; absent keys are disabled. */
    public Map<String, Boolean> hudBackgrounds = new HashMap<>();
    /** Library HUDs the user has dragged onto the screen, keyed by background ID. */
    public java.util.Set<String> placedHuds = new java.util.HashSet<>();
    /** Merge backgrounds whose hitboxes overlap or are separated by only a few pixels. */
    /** How one HUD element looks. Every field defaults to the unstyled look. */
    public static final class HudStyle {
        /** ARGB text colour, or 0 for Vanta's off-white. */
        public int textColor;
        public boolean rainbow;
        public boolean noShadow;
        /** Show "60" instead of "FPS  60". */
        public boolean hideLabel;
        public boolean colorByValue;
        public boolean hideWhenIdle;
        /** ARGB background colour, or 0 for the standard panel. */
        public int backgroundColor;

        public void copyLookFrom(HudStyle other) {
            textColor = other.textColor;
            rainbow = other.rainbow;
            noShadow = other.noShadow;
            hideLabel = other.hideLabel;
            backgroundColor = other.backgroundColor;
        }
    }

    private static final HudStyle UNSTYLED = new HudStyle();

    /** Styles by HUD background ID; elements without an entry are unstyled. */
    public Map<String, HudStyle> hudStyles = new HashMap<>();
    public boolean connectHudBackgrounds = true;
    /** Maximum empty space bridged between adjacent HUD backgrounds, in GUI pixels. */
    public int hudBackgroundConnectionGap = 4;

    private VantaClientPreferences() {}

    public static VantaClientPreferences get() {
        if (instance == null) load();
        return instance;
    }

    public static void load() {
        try {
            if (Files.isRegularFile(file())) {
                String text = Files.readString(file());
                instance = GSON.fromJson(text, VantaClientPreferences.class);
                com.google.gson.JsonElement parsed = com.google.gson.JsonParser.parseString(text);
                boolean knowsSetup = parsed.isJsonObject() && parsed.getAsJsonObject().has("setupDone");
                // An install that predates the setup wizard has already found its way around.
                if (instance != null && !knowsSetup && instance.tourSeen) {
                    instance.setupDone = true;
                    instance.menuHintShown = true;
                }
            }
        } catch (Exception exception) {
            System.err.println("[Vanta Client] Could not load interface preferences: " + exception.getMessage());
        }

        if (instance == null) instance = new VantaClientPreferences();
        if (instance.accent == null) instance.accent = Accent.BLUE;
        if (instance.titleStyle == null) instance.titleStyle = TitleStyle.LOBBY;
        if (instance.titleTab == null || !(instance.titleTab.equals("SINGLEPLAYER") || instance.titleTab.equals("MULTIPLAYER"))) instance.titleTab = "SINGLEPLAYER";
        instance.menuBlurStrength = Math.max(0, Math.min(10, instance.menuBlurStrength));
        if (instance.lobbyTime == null
                || !java.util.List.of("Auto", "Morning", "Noon", "Sunset", "Night").contains(instance.lobbyTime)) {
            instance.lobbyTime = "Auto";
        }
        if (instance.lastServerIp == null || instance.lastServerIp.length() > 256) instance.lastServerIp = "";
        if (instance.serverFolders == null) instance.serverFolders = new HashMap<>();
        if (instance.serverFolderOrder == null) instance.serverFolderOrder = new java.util.ArrayList<>();
        if (instance.serverLastJoined == null) instance.serverLastJoined = new HashMap<>();
        if (instance.serverFolderFilter == null) instance.serverFolderFilter = "";
        instance.serverFolders.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null
                || entry.getValue().isBlank());
        if (instance.remoteRelayEndpoint == null || instance.remoteRelayEndpoint.isBlank()
                || instance.remoteRelayEndpoint.length() > 256) {
            // Migrate existing installations that previously had no default relay configured.
            instance.remoteRelayEndpoint = DEFAULT_REMOTE_RELAY_ENDPOINT;
        } else {
            instance.remoteRelayEndpoint = instance.remoteRelayEndpoint.trim();
        }
        if (!Double.isFinite(instance.uiScale)) instance.uiScale = 1.0;
        instance.uiScale = Math.max(0.5, Math.min(1.2, instance.uiScale));
        if (!Double.isFinite(instance.panelOpacity) || Math.abs(instance.panelOpacity - 0.92) < 0.0001) {
            instance.panelOpacity = 0.85;
        }
        // Keep config-load bounds aligned with the Appearance slider (0.72–0.98).
        instance.panelOpacity = Math.max(0.72, Math.min(0.98, instance.panelOpacity));
        if (instance.hudGridSize != 8 && instance.hudGridSize != 16
                && instance.hudGridSize != 24 && instance.hudGridSize != 32) {
            instance.hudGridSize = 16;
        }
        if (instance.remoteWorldWhitelists == null) {
            instance.remoteWorldWhitelists = new HashMap<>();
        }
        instance.remoteWorldWhitelists.entrySet().removeIf(entry ->
                entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null);
        for (Set<String> profileIds : instance.remoteWorldWhitelists.values()) {
            Set<String> normalized = new HashSet<>();
            for (String profileId : profileIds) {
                if (profileId != null && profileId.matches(
                        "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                    normalized.add(profileId.toLowerCase(java.util.Locale.ROOT));
                }
            }
            profileIds.clear();
            profileIds.addAll(normalized);
        }
        if (instance.favoriteMods == null) instance.favoriteMods = new HashSet<>();
        if (instance.activeProfile == null) instance.activeProfile = "";
        if (instance.vanillaHudPositions == null) instance.vanillaHudPositions = new HashMap<>();
        if (instance.apiHudPositions == null) instance.apiHudPositions = new HashMap<>();
        instance.apiHudPositions.entrySet().removeIf(entry -> entry.getValue() == null
                || !Float.isFinite(entry.getValue().x) || !Float.isFinite(entry.getValue().y)
                || !Float.isFinite(entry.getValue().scale));
        if (instance.hudBackgrounds == null) instance.hudBackgrounds = new HashMap<>();
        if (instance.placedHuds == null) instance.placedHuds = new java.util.HashSet<>();
        if (instance.hudStyles == null) instance.hudStyles = new HashMap<>();
        instance.hudStyles.values().removeIf(java.util.Objects::isNull);
        instance.hudBackgrounds.entrySet().removeIf(entry ->
                entry.getKey() == null || entry.getKey().isBlank()
                        || !Boolean.TRUE.equals(entry.getValue()));
        instance.hudBackgroundConnectionGap =
                Math.max(0, Math.min(24, instance.hudBackgroundConnectionGap));
        instance.vanillaHudPositions.entrySet().removeIf(entry -> entry.getValue() == null);
        for (HudPosition position : instance.vanillaHudPositions.values()) {
            if (!Float.isFinite(position.x)) position.x = 0.0f;
            if (!Float.isFinite(position.y)) position.y = 0.0f;
            if (!Float.isFinite(position.scale)) position.scale = 1.0f;
            position.x = Math.max(0.0f, Math.min(1.0f, position.x));
            position.y = Math.max(0.0f, Math.min(1.0f, position.y));
            position.scale = Math.max(0.25f, Math.min(3.0f, position.scale));
        }
    }

    /** Interface preferences captured in profiles; remote-sharing settings are never included. */
    public com.google.gson.JsonObject profileSnapshot() {
        com.google.gson.JsonObject json = GSON.toJsonTree(this).getAsJsonObject();
        json.remove("remoteRelayEndpoint");
        json.remove("remoteMaximumIpPrivacy");
        json.remove("remoteWorldWhitelists");
        json.remove("favoriteMods");
        json.remove("activeProfile");
        json.remove("tourSeen");
        json.remove("memoryWarningDismissed");
        json.remove("setupDone");
        json.remove("serverFolders");
        json.remove("serverFolderOrder");
        json.remove("serverLastJoined");
        json.remove("serverFolderFilter");
        json.remove("menuHintShown");
        json.remove("memoryAdviceMuted");
        json.remove("memoryAdviceLastNotice");
        json.remove("fpsAdviceLastNotice");
        return json;
    }

    /** Applies a profile snapshot while keeping remote-sharing settings, favourites and the active profile. */
    public static void applyProfileSnapshot(com.google.gson.JsonObject snapshot) {
        VantaClientPreferences current = get();
        VantaClientPreferences restored = GSON.fromJson(snapshot, VantaClientPreferences.class);
        if (restored == null) return;
        restored.remoteRelayEndpoint = current.remoteRelayEndpoint;
        restored.remoteMaximumIpPrivacy = current.remoteMaximumIpPrivacy;
        restored.remoteWorldWhitelists = current.remoteWorldWhitelists;
        restored.favoriteMods = current.favoriteMods;
        restored.activeProfile = current.activeProfile;
        restored.tourSeen = current.tourSeen;
        restored.memoryWarningDismissed = current.memoryWarningDismissed;
        restored.setupDone = current.setupDone;
        restored.serverFolders = current.serverFolders;
        restored.serverFolderOrder = current.serverFolderOrder;
        restored.serverLastJoined = current.serverLastJoined;
        restored.serverFolderFilter = current.serverFolderFilter;
        restored.menuHintShown = current.menuHintShown;
        restored.memoryAdviceMuted = current.memoryAdviceMuted;
        restored.memoryAdviceLastNotice = current.memoryAdviceLastNotice;
        restored.fpsAdviceLastNotice = current.fpsAdviceLastNotice;
        instance = restored;
        if (instance.accent == null) instance.accent = Accent.BLUE;
        if (instance.lobbyTime == null
                || !java.util.List.of("Auto", "Morning", "Noon", "Sunset", "Night").contains(instance.lobbyTime)) {
            instance.lobbyTime = "Auto";
        }
        instance.uiScale = Math.max(0.5, Math.min(1.2, Double.isFinite(instance.uiScale) ? instance.uiScale : 1.0));
        instance.panelOpacity = Math.max(0.72, Math.min(0.98,
                Double.isFinite(instance.panelOpacity) ? instance.panelOpacity : 0.85));
        if (instance.vanillaHudPositions == null) instance.vanillaHudPositions = new HashMap<>();
        if (instance.hudBackgrounds == null) instance.hudBackgrounds = new HashMap<>();
        if (instance.placedHuds == null) instance.placedHuds = new java.util.HashSet<>();
        save();
    }

    /** The style to draw with. Treat it as read-only; use {@link #editHudStyle} to change it. */
    public HudStyle hudStyle(String hudId) {
        HudStyle style = hudStyles.get(hudId);
        return style == null ? UNSTYLED : style;
    }

    public HudStyle editHudStyle(String hudId) {
        return hudStyles.computeIfAbsent(hudId, ignored -> new HudStyle());
    }

    public boolean isHudPlaced(String hudId) {
        return hudId != null && placedHuds.contains(hudId);
    }

    public void setHudPlaced(String hudId, boolean placed) {
        if (hudId == null || hudId.isBlank()) return;
        if (placed) placedHuds.add(hudId);
        else placedHuds.remove(hudId);
        save();
    }

    public boolean isHudBackgroundEnabled(String backgroundId) {
        return backgroundId != null && Boolean.TRUE.equals(hudBackgrounds.get(backgroundId));
    }

    public void setHudBackgroundEnabled(String backgroundId, boolean enabled) {
        if (backgroundId == null || backgroundId.isBlank()) return;
        if (enabled) hudBackgrounds.put(backgroundId, true);
        else hudBackgrounds.remove(backgroundId);
        save();
    }

    public static void save() {
        VantaClientPreferences current = get();
        Path target = file();
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            try (var writer = Files.newBufferedWriter(temporary)) {
                GSON.toJson(current, writer);
            }
            try {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException unsupportedAtomicMove) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            System.err.println("[Vanta Client] Could not save interface preferences: " + exception.getMessage());
            try { Files.deleteIfExists(temporary); } catch (IOException ignored) {}
        }
    }
}
