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
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.level.storage.LevelSummary;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Arrays;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Vanta's world list. Replaces vanilla's Select World screen.
 */
public final class VantaWorldsScreen extends Screen implements VantaCompose.Screen, name.vantaclient.client.gui.lobby.VantaLobbyBackdrop {
    private static final int MAX_WIDTH = 1000;
    private static final int MAX_HEIGHT = 560;
    private static final List<String> SORTS = List.of("Last played", "Name");
    private static List<LevelSummary> cache;

    private final Screen parent;
    private VantaUiRuntime runtime;
    private VantaClientPreferences preferences;
    private List<LevelSummary> worlds = List.of();
    private final Map<String, byte[]> icons = new HashMap<>();
    private LevelSummary selected;
    private boolean loading;
    private boolean rebuildQueued;
    private long lastNanos;

    public VantaWorldsScreen(Screen parent) {
        super(Component.literal("Select World"));
        this.parent = parent;
    }
    // ------------------------------------------------------------------ data

    @Override
    protected void init() {
        preferences = VantaClientPreferences.get();
        if (cache != null) worlds = sorted(cache);
        load();
        rebuildUi();
    }

    private List<LevelSummary> sorted(List<LevelSummary> source) {
        List<LevelSummary> list = new ArrayList<>(source);
        if ("Name".equals(preferences.worldSort)) {
            list.sort(Comparator.comparing((LevelSummary w) -> w.getLevelName().toLowerCase(Locale.ROOT)));
        } else {
            list.sort(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed());
        }
        return list;
    }

    private void load() {
        if (loading) return;
        loading = true;
        try {
            var source = minecraft.getLevelSource();
            source.loadLevelSummaries(source.findLevelCandidates()).whenCompleteAsync((summaries, error) -> {
                loading = false;
                cache = error != null || summaries == null ? List.of() : new ArrayList<>(summaries);
                worlds = sorted(cache);
                queueRebuild();
            }, minecraft);
        } catch (Exception error) {
            loading = false;
            worlds = List.of();
        }
    }

    private void play(LevelSummary world) {
        if (world == null || !world.primaryActionActive()) return;
        minecraft.createWorldOpenFlows().openWorld(world.getLevelId(), () -> minecraft.gui.setScreen(this));
    }

    private void queueRebuild() {
        rebuildQueued = true;
    }

    private byte[] iconOf(LevelSummary world) {
        return icons.computeIfAbsent(world.getLevelId(), id -> {
            try {
                var path = world.getIcon();
                return path != null && Files.isRegularFile(path) ? Files.readAllBytes(path) : new byte[0];
            } catch (Exception error) {
                return new byte[0];
            }
        });
    }

    private static String ago(long millis) {
        if (millis <= 0L) return "Never played";
        long minutes = Math.max(0L, (System.currentTimeMillis() - millis) / 60_000L);
        if (minutes < 1) return "Played just now";
        if (minutes < 60) return "Played " + minutes + " min ago";
        long hours = minutes / 60;
        if (hours < 24) return "Played " + hours + (hours == 1 ? " hour ago" : " hours ago");
        long days = hours / 24;
        if (days < 60) return "Played " + days + (days == 1 ? " day ago" : " days ago");
        return "Played " + (days / 30) + " months ago";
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
            MenuTheme.window(g, x, y, w, h, 18, st.mouseX(), st.mouseY());
        }));

        VantaUiNode page = VantaUiNode.column(0, 0);
        VantaUiNode bar = VantaUiNode.row(10, 22).height(84).align(VantaUiNode.Alignment.CENTER);
        bar.add(MenuComponents.iconButton(MenuIcons.Icon.ARROW_LEFT, "Back", true, this::onClose));
        bar.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.text(g, f, "Worlds", x + 6, y + h / 2 - 8, MenuTheme.ink(), MenuTheme.FONT_HEADING);
            int count = worlds.size();
            String line = loading && count == 0 ? "Loading" : count == 0 ? "No worlds yet" : count + (count == 1 ? " world" : " worlds");
            MenuTheme.text(g, f, line, x + 6, y + h / 2 + 16, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }).flex(1).height(48));
        bar.add(MenuComponents.iconButton(MenuIcons.Icon.RESET, "Refresh", true, () -> { icons.clear(); load(); }));
        if (!worlds.isEmpty() || loading) { // the empty state has its own, larger button
            bar.add(MenuComponents.button(font, "New world", MenuIcons.Icon.PLUS, true,
                    () -> CreateWorldScreen.openFresh(minecraft, () -> minecraft.gui.setScreen(this))));
        }
        page.add(bar);

        VantaUiNode options = VantaUiNode.row(8, 22).height(44).align(VantaUiNode.Alignment.CENTER);
        for (String sort : SORTS) {
            boolean on = sort.equals(preferences.worldSort == null ? SORTS.get(0) : preferences.worldSort);
            options.add(MenuComponents.chip(font, null, sort, on, () -> {
                preferences.worldSort = sort;
                VantaClientPreferences.save();
                worlds = sorted(worlds);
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
        if (worlds.isEmpty() && !loading) {
            body.add(VantaUiNode.spacer(28));
            body.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
                int badge = 64;
                int bx = x + (w - badge) / 2;
                name.vantaclient.client.gui.nvg.Vg.glow(g, bx, y + 6, badge, badge, 20, 26,
                        MenuTheme.alpha(MenuTheme.accent(), 90));
                MenuTheme.fill(g, bx, y + 6, badge, badge, 20, MenuTheme.alpha(MenuTheme.accent(), 56));
                MenuIcons.draw(g, MenuIcons.Icon.PLUS, bx + 18, y + 24, 28, MenuTheme.ink());
                MenuTheme.textCentered(g, f, "Your first world starts here", x + w / 2, y + 102,
                        MenuTheme.ink(), MenuTheme.FONT_HEADING);
            }).height(122));
            VantaUiNode action = VantaUiNode.row(0, 0).height(40);
            action.add(VantaUiNode.spacer(1).flex(1));
            action.add(MenuComponents.button(font, "Create a world", MenuIcons.Icon.PLUS, true,
                    () -> CreateWorldScreen.openFresh(minecraft, () -> minecraft.gui.setScreen(this))));
            action.add(VantaUiNode.spacer(1).flex(1));
            body.add(action);
        }
        for (LevelSummary world : worlds) body.add(worldRow(world));
        page.add(body);
        shell.add(page);
        return shell;
    }

    private VantaUiNode worldRow(LevelSummary world) {
        boolean compact = preferences.serverCompact;
        int rowHeight = compact ? 56 : 80;
        int iconSize = compact ? 40 : 56;
        boolean playable = world.primaryActionActive();
        VantaUiNode row = VantaUiNode.row(12, 12).height(rowHeight)
                .background(MenuTheme.row()).border(MenuTheme.t(0x1FFFFFFF)).radius(14)
                .align(VantaUiNode.Alignment.CENTER);
        row.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> drawIcon(g, f, world, x, y, w)).size(iconSize, iconSize));
        row.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            if (selected == world) MenuTheme.outline(g, x - 6, y - 6, w + 12, h + 12, 12, MenuTheme.alpha(MenuTheme.accent(), 150));
            else if (st.hover() > 0.01f) MenuTheme.fill(g, x - 6, y - 6, w + 12, h + 12, 12,
                    MenuTheme.alpha(MenuTheme.wash(), Math.round(14 * st.hover())));
            int top = y + (compact ? h / 2 : 10);
            MenuTheme.text(g, f, MenuTheme.fit(f, world.getLevelName(), w, MenuTheme.FONT_MEDIUM), x, top, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            if (!compact) {
                String detail = playable ? ago(world.getLastPlayed()) : "Can't be opened";
                MenuTheme.text(g, f, detail, x, y + 30, playable ? MenuTheme.textDim() : 0xFFE5484D, MenuTheme.FONT_SMALL);
                MenuTheme.text(g, f, MenuTheme.fit(f, world.getLevelId(), w, MenuTheme.FONT_SMALL), x, y + h - 8,
                        MenuTheme.textMuted(), MenuTheme.FONT_SMALL);
            }
        }).flex(1).height(rowHeight - 24).onClick(() -> selected = world));
        if (playable) row.add(MenuComponents.button(font, "Play", null, true, () -> play(world)).height(36));
        return row;
    }

    private void drawIcon(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, LevelSummary world, int x, int y, int size) {
        byte[] icon = iconOf(world);
        if (icon.length > 0) {
            Vg.imagePng(g, "world:" + world.getLevelId() + ":" + Arrays.hashCode(icon), icon, x, y, size, size);
            MenuTheme.outline(g, x, y, size, size, 8, MenuTheme.t(0x30FFFFFF));
            return;
        }
        float hue = ((world.getLevelName().hashCode() & 0x7FFFFFFF) % 360) / 360.0f;
        int base = java.awt.Color.HSBtoRGB(hue, 0.38f, 0.55f) | 0xFF000000;
        MenuTheme.fill(g, x, y, size, size, 10, MenuTheme.mix(base, 0xFF101113, 0.45f));
        String letter = world.getLevelName().isBlank() ? "?" : world.getLevelName().substring(0, 1).toUpperCase(Locale.ROOT);
        MenuTheme.textCentered(g, f, letter, x + size / 2, y + size / 2, 0xFFFFFFFF, MenuTheme.FONT_HEADING);
    }

    // ------------------------------------------------------------------ screen

    @Override
    public void tick() {
        super.tick();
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
        if ((key == 257 || key == 335) && selected != null) { // enter
            play(selected);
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
