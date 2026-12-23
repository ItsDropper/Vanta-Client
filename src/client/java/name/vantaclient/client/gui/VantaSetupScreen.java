package name.vantaclient.client.gui;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.feature.ArmorHudFeature;
import name.vantaclient.client.feature.ChatTimestampsFeature;
import name.vantaclient.client.feature.ChatToolsFeature;
import name.vantaclient.client.feature.CpsHudFeature;
import name.vantaclient.client.feature.Feature;
import name.vantaclient.client.feature.FpsHudFeature;
import name.vantaclient.client.feature.FullbrightFeature;
import name.vantaclient.client.feature.KeystrokesFeature;
import name.vantaclient.client.feature.LowFireFeature;
import name.vantaclient.client.feature.MotionBlurFeature;
import name.vantaclient.client.feature.OgAnimationsFeature;
import name.vantaclient.client.feature.PingHudFeature;
import name.vantaclient.client.feature.PotionEffectsFeature;
import name.vantaclient.client.feature.ProfileManager;
import name.vantaclient.client.feature.ZoomFeature;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.framework.VantaUiRuntime;
import name.vantaclient.client.gui.lobby.VantaLobbyBackdrop;
import name.vantaclient.client.gui.lobby.VantaLobbyScene;
import name.vantaclient.client.gui.menu.MenuComponents;
import name.vantaclient.client.gui.menu.MenuIcons;
import name.vantaclient.client.gui.menu.MenuText;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.menu.ModSettingsPage;
import name.vantaclient.client.init.Keybinds;
import name.vantaclient.client.util.MemoryAdvisor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * First-run setup. Four steps: a video preset picked from how fast this computer actually runs the menu,
 * which HUDs to show, a few gameplay conveniences, and a review. Nothing changes until Finish.
 */
public final class VantaSetupScreen extends Screen implements VantaCompose.Screen, VantaLobbyBackdrop {
    /** Video presets. "Keep" leaves the player's current video settings alone. */
    public enum Preset {
        PERFORMANCE("Performance", "Highest frame rate", 8, 6, 0.75, false, 1, ParticleStatus.DECREASED),
        BALANCED("Balanced", "Good looks, steady frames", 12, 8, 1.0, true, 3, ParticleStatus.ALL),
        QUALITY("Quality", "Far views, full detail", 18, 12, 1.5, true, 5, ParticleStatus.ALL),
        KEEP("Keep mine", "Do not change video settings", 0, 0, 0, true, 0, ParticleStatus.ALL);

        final String label;
        final String tagline;
        final int renderDistance;
        final int simulationDistance;
        final double entityDistance;
        final boolean entityShadows;
        final int biomeBlend;
        final ParticleStatus particles;

        Preset(String label, String tagline, int renderDistance, int simulationDistance, double entityDistance,
               boolean entityShadows, int biomeBlend, ParticleStatus particles) {
            this.label = label;
            this.tagline = tagline;
            this.renderDistance = renderDistance;
            this.simulationDistance = simulationDistance;
            this.entityDistance = entityDistance;
            this.entityShadows = entityShadows;
            this.biomeBlend = biomeBlend;
            this.particles = particles;
        }

        public String label() { return label; }

        /** Render distance after the memory limit: under 3 GB of heap, views past 10 chunks cause stutter. */
        public int renderDistanceFor(long maxHeapMb) {
            return maxHeapMb < 3000 ? Math.min(renderDistance, 10) : renderDistance;
        }

        public String summary(long maxHeapMb) {
            if (this == KEEP) return "Leaves render distance, particles and shadows as they are.";
            return renderDistanceFor(maxHeapMb) + " chunk view, " + simulationDistance + " chunks simulated, "
                    + (particles == ParticleStatus.ALL ? "all" : "fewer") + " particles, entity shadows "
                    + (entityShadows ? "on" : "off") + ".";
        }
    }

    /** Picks a preset from the average menu frame rate and the memory Minecraft has. Pure so it can be tested. */
    public static Preset recommend(double averageFps, long maxHeapMb) {
        Preset byFrames = averageFps < 45 ? Preset.PERFORMANCE : averageFps < 100 ? Preset.BALANCED : Preset.QUALITY;
        if (maxHeapMb < 2048) return Preset.PERFORMANCE;
        if (maxHeapMb < 3000 && byFrames == Preset.QUALITY) return Preset.BALANCED;
        return byFrames;
    }

    private record Choice(String id, String title, String description, Feature feature) {}

    private static final List<Choice> HUD_CHOICES = List.of(
            new Choice("fps", "FPS counter", "Your frame rate, always in view.", FpsHudFeature.INSTANCE),
            new Choice("ping", "Ping", "Latency to the server you are on.", PingHudFeature.INSTANCE),
            new Choice("cps", "Clicks per second", "Left and right clicks over the last second.", CpsHudFeature.INSTANCE),
            new Choice("keys", "Keystrokes", "Movement and jump keys as you press them.", KeystrokesFeature.INSTANCE),
            new Choice("armor", "Armor", "Armor pieces with their remaining durability.", ArmorHudFeature.INSTANCE),
            new Choice("potions", "Potion effects", "Active effects and how long they last.", PotionEffectsFeature.INSTANCE));

    private static final List<Choice> GAMEPLAY_CHOICES = List.of(
            new Choice("fullbright", "Fullbright", "See clearly in caves and at night. Press K to toggle.",
                    FullbrightFeature.INSTANCE),
            new Choice("zoom", "Zoom", "Hold C to zoom in and scroll to adjust it.", ZoomFeature.INSTANCE),
            new Choice("chat", "Chat tools", "Search chat with Ctrl+F, merge repeated lines, keep more history.",
                    ChatToolsFeature.INSTANCE),
            new Choice("timestamps", "Chat timestamps", "Show the time in front of each chat message.",
                    ChatTimestampsFeature.INSTANCE),
            new Choice("og", "1.8 animations", "Classic swing, block and bow animations.", OgAnimationsFeature.INSTANCE),
            new Choice("lowfire", "Low fire", "Lowers the fire overlay so you can see while burning.",
                    LowFireFeature.INSTANCE));

    private static final String[] STEP_TITLES = {"Performance", "HUD", "Gameplay", "Finish"};
    private static final String[] STEP_SUBTITLES = {
            "Pick how Minecraft should look and run on this computer.",
            "Choose what stays on screen while you play.",
            "Turn on the conveniences you want.",
            "Review your choices. Nothing is changed until you finish."};
    private static final int MAX_WIDTH = 940;
    private static final int MAX_HEIGHT = 600;
    private static final int MEASURE_FROM_TICK = 20;
    private static final int MEASURE_UNTIL_TICK = 120;

    private final Screen parent;
    private VantaUiRuntime runtime;
    private int step;
    private Preset preset = Preset.BALANCED;
    private boolean presetChosen;
    private final Map<String, Boolean> choices = new LinkedHashMap<>();

    private int ticks;
    private long fpsSum;
    private int fpsSamples;
    private boolean finished;

    public VantaSetupScreen(Screen parent) {
        super(Component.literal("Set up Vanta Client"));
        this.parent = parent;
        for (Choice choice : HUD_CHOICES) choices.put(choice.id(), choice.feature().isEnabled());
        for (Choice choice : GAMEPLAY_CHOICES) choices.put(choice.id(), choice.feature().isEnabled());
    }

    // ------------------------------------------------------------------ state

    private boolean measured() {
        return ticks >= MEASURE_UNTIL_TICK && fpsSamples > 0;
    }

    private double averageFps() {
        return fpsSamples == 0 ? 0.0 : fpsSum / (double) fpsSamples;
    }

    private Preset recommended() {
        return recommend(averageFps(), MemoryAdvisor.heapNowMb()[1]);
    }

    private boolean on(String id) {
        return Boolean.TRUE.equals(choices.get(id));
    }

    /** Test hook: jump to a step. */
    public void showStep(int target) {
        step = Math.max(0, Math.min(STEP_TITLES.length - 1, target));
        rebuildUi();
    }

    /** Test hook: pretend the menu frame rate has been measured. */
    public void setMeasuredFpsForTest(double fps) {
        ticks = MEASURE_UNTIL_TICK;
        fpsSum = Math.round(fps);
        fpsSamples = 1;
        if (!presetChosen) preset = recommended();
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        rebuildUi();
    }

    private void rebuildUi() {
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            if (runtime != null) runtime.dispose();
            runtime = new VantaUiRuntime(buildRoot());
            runtime.setVector(true);
            runtime.setScale((float) VantaClientPreferences.get().uiScale);
            runtime.setZoom(zoom());
            runtime.setMaxViewportSize(MAX_WIDTH, MAX_HEIGHT);
            runtime.layout(font, width, height);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    private float zoom() {
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        if (!Float.isFinite(guiScale) || guiScale <= 0) guiScale = 1.0f;
        float userScale = (float) VantaClientPreferences.get().uiScale;
        if (!Float.isFinite(userScale) || userScale <= 0) userScale = 1.0f;
        float fit = Math.min(width * guiScale * 0.86f / MAX_WIDTH, height * guiScale * 0.84f / MAX_HEIGHT) / userScale;
        float stepped = Math.round(fit * 8.0f) / 8.0f;
        return Math.max(0.5f, Math.min(3.0f, stepped));
    }

    private VantaUiNode buildRoot() {
        VantaUiNode shell = VantaUiNode.stack(0);
        shell.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.fill(g, x - 3, y + 4, w + 6, h + 4, 20, 0x1E000000);
            MenuTheme.gradient(g, x, y, w, h, 16, MenuTheme.panel(), MenuTheme.panelBottom());
            MenuTheme.outline(g, x, y, w, h, 16, MenuTheme.t(0x38FFFFFF));
        }));

        VantaUiNode page = VantaUiNode.column(0, 0);
        page.add(header());
        VantaUiNode body = VantaUiNode.column(12, 24).flex(1);
        switch (step) {
            case 0 -> addPerformance(body);
            case 1 -> addChoices(body, HUD_CHOICES,
                    "Every HUD can be moved and resized later in the HUD editor.");
            case 2 -> addChoices(body, GAMEPLAY_CHOICES, null);
            default -> addReview(body);
        }
        page.add(body);
        page.add(footer());
        shell.add(page);
        return shell;
    }

    private VantaUiNode header() {
        VantaUiNode header = VantaUiNode.column(0, 0).height(96);
        header.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.text(g, f, step == 0 ? "Set up Vanta Client" : STEP_TITLES[step], x + 28, y + 32, MenuTheme.ink(),
                    MenuTheme.FONT_HEADING);
            MenuTheme.text(g, f, MenuTheme.fit(f, STEP_SUBTITLES[step], w - 56, MenuTheme.FONT_SMALL), x + 28, y + 58,
                    MenuTheme.textDim(), MenuTheme.FONT_SMALL);
            // Four segments, one per step; the finished and current ones are filled.
            int gap = 6;
            int segment = Math.min(70, (w - 56 - 3 * gap) / 4);
            int total = segment * 4 + gap * 3;
            int startX = x + w - 28 - total;
            for (int i = 0; i < 4; i++) {
                int color = i <= step ? MenuTheme.accent() : MenuTheme.alpha(MenuTheme.wash(), 30);
                MenuTheme.fill(g, startX + i * (segment + gap), y + 30, segment, 4, 2, color);
                String label = STEP_TITLES[i];
                MenuTheme.text(g, f, label, startX + i * (segment + gap), y + 48,
                        i == step ? MenuTheme.ink() : MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
            }
        }));
        return header;
    }

    private VantaUiNode footer() {
        VantaUiNode footer = VantaUiNode.row(10, 20).height(72).align(VantaUiNode.Alignment.CENTER);
        footer.add(MenuComponents.button(font, "Skip setup", null, false, this::skip));
        footer.add(VantaUiNode.spacer(1).flex(1));
        if (step > 0) footer.add(MenuComponents.button(font, "Back", MenuIcons.Icon.ARROW_LEFT, false, () -> showStep(step - 1)));
        boolean last = step == STEP_TITLES.length - 1;
        footer.add(MenuComponents.button(font, last ? "Finish" : "Next", last ? MenuIcons.Icon.CHECK : MenuIcons.Icon.ARROW_RIGHT,
                true, last ? this::finish : () -> showStep(step + 1)));
        return footer;
    }

    // ------------------------------------------------------------------ steps

    private void addPerformance(VantaUiNode body) {
        body.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            int cores = Runtime.getRuntime().availableProcessors();
            long[] system = MemoryAdvisor.systemMemoryMb();
            long heap = MemoryAdvisor.heapNowMb()[1];
            String computer = (system[0] > 0 ? MemoryAdvisor.formatGb(system[0]) + " memory, " : "")
                    + cores + " threads, Minecraft can use " + MemoryAdvisor.formatGb(heap);
            MenuTheme.text(g, f, MenuTheme.fit(f, "This computer: " + computer, w, MenuTheme.FONT_SMALL), x, y + 10,
                    MenuTheme.textDim(), MenuTheme.FONT_SMALL);
            String speed = measured()
                    ? "The menu runs at about " + Math.round(averageFps()) + " FPS here, so " + recommended().label
                    + " is recommended."
                    : "Measuring how fast the menu runs on this computer...";
            MenuTheme.text(g, f, MenuTheme.fit(f, speed, w, MenuTheme.FONT_UI), x, y + 34, MenuTheme.ink(),
                    MenuTheme.FONT_UI);
        }).height(52));

        VantaUiNode cards = VantaUiNode.row(12, 0).height(236);
        for (Preset candidate : Preset.values()) cards.add(presetCard(candidate).flex(1));
        body.add(cards);

        body.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            long heap = MemoryAdvisor.heapNowMb()[1];
            String note = heap < 3000
                    ? "Minecraft only has " + MemoryAdvisor.formatGb(heap) + ", so views are capped at 10 chunks."
                    + " Preferences > Performance explains how to give it more."
                    : "Views are capped automatically if Minecraft runs short of memory.";
            MenuTheme.text(g, f, MenuTheme.fit(f, note, w, MenuTheme.FONT_SMALL), x, y + h / 2, MenuTheme.textMuted(),
                    MenuTheme.FONT_SMALL);
        }).height(26));
    }

    private VantaUiNode presetCard(Preset candidate) {
        return VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            boolean selected = preset == candidate;
            boolean suggested = measured() && recommended() == candidate;
            MenuTheme.fill(g, x, y, w, h, 14, selected ? MenuTheme.alpha(MenuTheme.accent(), 30)
                    : MenuTheme.mix(MenuTheme.card(), MenuTheme.cardHover(), st.hover()));
            MenuTheme.outline(g, x, y, w, h, 14, selected ? MenuTheme.accent()
                    : MenuTheme.mix(MenuTheme.borderRest(), MenuTheme.borderHover(), st.hover()));
            int pad = 16;
            MenuTheme.text(g, f, candidate.label, x + pad, y + 28, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            MenuTheme.text(g, f, MenuTheme.fit(f, candidate.tagline, w - 2 * pad, MenuTheme.FONT_SMALL), x + pad, y + 50,
                    MenuTheme.textDim(), MenuTheme.FONT_SMALL);
            int line = 0;
            for (String part : MenuText.wrap(f, candidate.summary(MemoryAdvisor.heapNowMb()[1]), w - 2 * pad,
                    MenuTheme.FONT_SMALL, 6)) {
                MenuTheme.text(g, f, part, x + pad, y + 84 + line * 17, MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
                line++;
            }
            if (suggested) {
                int badgeW = MenuTheme.width(f, "Recommended", MenuTheme.FONT_SMALL) + 20;
                MenuTheme.fill(g, x + pad, y + h - 38, badgeW, 22, 11, MenuTheme.alpha(MenuTheme.accent(), 52));
                MenuTheme.text(g, f, "Recommended", x + pad + 10, y + h - 27, MenuTheme.lift(MenuTheme.accent(), 0.45f),
                        MenuTheme.FONT_SMALL);
            }
        }).onClick(() -> {
            preset = candidate;
            presetChosen = true;
        });
    }

    private void addChoices(VantaUiNode body, List<Choice> list, String note) {
        VantaUiNode scroll = VantaUiNode.column(10, 0).flex(1).scrollable();
        int descriptionWidth = Math.max(160, Math.min(MAX_WIDTH, width * 3) - 116 - 200);
        for (Choice choice : list) {
            scroll.add(MenuComponents.settingRow(font, choice.title(), choice.description(),
                    ModSettingsPage.toggleControl(() -> on(choice.id()), value -> choices.put(choice.id(), value)),
                    116, descriptionWidth));
        }
        body.add(scroll);
        if (note != null) {
            body.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                    MenuTheme.text(g, f, MenuTheme.fit(f, note, w, MenuTheme.FONT_SMALL), x, y + h / 2,
                            MenuTheme.textMuted(), MenuTheme.FONT_SMALL)).height(24));
        }
    }

    private void addReview(VantaUiNode body) {
        long heap = MemoryAdvisor.heapNowMb()[1];
        String video = preset == Preset.KEEP ? "Your current video settings stay as they are."
                : preset.label + ": " + preset.summary(heap);
        body.add(summaryCard("Video", video));
        body.add(summaryCard("HUDs", names(HUD_CHOICES, "None. You can add them any time in Mods.")));
        body.add(summaryCard("Gameplay", names(GAMEPLAY_CHOICES, "None. You can add them any time in Mods.")));
        boolean firstProfile = ProfileManager.list().isEmpty();
        body.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            String keys = on("zoom") && Keybinds.zoomKey != null
                    ? "Hold " + Keybinds.zoomKey.getTranslatedKeyMessage().getString() + " to zoom. " : "";
            String menu = Keybinds.guiKey == null ? "" : "Press " + Keybinds.guiKey.getTranslatedKeyMessage().getString()
                    + " in game to open the Vanta menu. ";
            String saved = firstProfile
                    ? "Your choices are saved as a profile named \"My setup\"."
                    : "Your existing profiles are not changed.";
            int line = 0;
            for (String part : MenuText.wrap(f, keys + menu + saved, w, MenuTheme.FONT_SMALL, 3)) {
                MenuTheme.text(g, f, part, x, y + 10 + line * 17, MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
                line++;
            }
        }).flex(1));
    }

    private VantaUiNode summaryCard(String label, String value) {
        return VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.fill(g, x, y, w, h, 12, MenuTheme.row());
            MenuTheme.outline(g, x, y, w, h, 12, MenuTheme.borderRest());
            MenuTheme.text(g, f, label, x + 18, y + 22, MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
            int line = 0;
            for (String part : MenuText.wrap(f, value, w - 130, MenuTheme.FONT_UI, 2)) {
                MenuTheme.text(g, f, part, x + 112, y + 22 + line * 20, MenuTheme.ink(), MenuTheme.FONT_UI);
                line++;
            }
        }).height(66);
    }

    private String names(List<Choice> list, String none) {
        List<String> chosen = new ArrayList<>();
        for (Choice choice : list) if (on(choice.id())) chosen.add(choice.title());
        return chosen.isEmpty() ? none : String.join(", ", chosen);
    }

    // ------------------------------------------------------------------ applying

    /** Applies every choice for real and records that setup is done. */
    void finish() {
        if (finished) return;
        finished = true;
        for (Choice choice : HUD_CHOICES) apply(choice);
        for (Choice choice : GAMEPLAY_CHOICES) apply(choice);
        applyPreset(preset, minecraft.options);
        DropperUtilsConfig.save();
        if (ProfileManager.list().isEmpty()) ProfileManager.create("My setup");
        markDone();
        VantaNotificationManager.success("Setup complete", "Your choices are saved. Change them any time in Mods.");
        close();
    }

    private void apply(Choice choice) {
        boolean wanted = on(choice.id());
        Feature feature = choice.feature();
        if (feature.isEnabled() == wanted) return;
        feature.setEnabled(wanted);
        feature.saveConfig();
    }

    /** Writes the preset's video settings to the options and saves them. Does nothing for KEEP. */
    public static void applyPreset(Preset preset, Options options) {
        if (preset == null || preset == Preset.KEEP) return;
        long heap = MemoryAdvisor.heapNowMb()[1];
        options.renderDistance().set(preset.renderDistanceFor(heap));
        options.simulationDistance().set(preset.simulationDistance);
        options.entityDistanceScaling().set(preset.entityDistance);
        options.entityShadows().set(preset.entityShadows);
        options.biomeBlendRadius().set(preset.biomeBlend);
        options.particles().set(preset.particles);
        if (preset == Preset.PERFORMANCE && MotionBlurFeature.INSTANCE.isEnabled()) {
            MotionBlurFeature.INSTANCE.setEnabled(false);
            MotionBlurFeature.INSTANCE.saveConfig();
        }
        options.save();
    }

    private void skip() {
        markDone();
        close();
    }

    private static void markDone() {
        VantaClientPreferences.get().setupDone = true;
        VantaClientPreferences.save();
    }

    private void close() {
        minecraft.gui.setScreen(parent);
    }

    // ------------------------------------------------------------------ screen plumbing

    @Override
    public void tick() {
        super.tick();
        ticks++;
        if (ticks >= MEASURE_FROM_TICK && ticks < MEASURE_UNTIL_TICK) {
            fpsSum += minecraft.getFps();
            fpsSamples++;
        } else if (ticks == MEASURE_UNTIL_TICK && !presetChosen && fpsSamples > 0) {
            preset = recommended();
        }
        if (runtime != null) runtime.tick();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        VantaLobbyScene.update(mouseX, mouseY, width, height);
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            VantaWidgetStyle.renderBackdrop(graphics, width, height);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
        if (runtime != null) {
            runtime.setScale((float) VantaClientPreferences.get().uiScale);
            runtime.render(graphics, font, width, height, mouseX, mouseY);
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
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (runtime != null && runtime.charTyped(event.codepoint())) return true;
        return super.charTyped(event);
    }

    @Override
    public void removed() {
        if (runtime != null) runtime.dispose();
        super.removed();
    }

    /** Escape skips setup rather than leaving it to reappear on every launch. */
    @Override
    public void onClose() {
        skip();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
