package name.vantaclient.client.gui;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.framework.VantaUiNode;
import name.vantaclient.client.gui.framework.VantaUiRuntime;
import name.vantaclient.client.gui.menu.MenuComponents;
import name.vantaclient.client.gui.menu.MenuIcons;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.util.ChatLog;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Searches every chat line received this session. Opened with Ctrl+F from the chat screen. A query
 * written as /pattern/ is a regular expression; clicking a line copies it.
 */
public final class VantaChatSearchScreen extends Screen implements VantaCompose.Screen {
    private static final int MAX_WIDTH = 900;
    private static final int MAX_HEIGHT = 620;
    private static final int RESULT_LIMIT = 250;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);

    private final Screen parent;
    private VantaUiRuntime runtime;
    private VantaUiNode searchNode;
    private String query = "";
    private List<ChatLog.Entry> results = List.of();
    private boolean dirty;

    public VantaChatSearchScreen(Screen parent) {
        super(Component.literal("Search chat"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        rebuildUi();
    }

    private void rebuildUi() {
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            if (runtime != null) runtime.dispose();
            results = ChatLog.search(query, RESULT_LIMIT);
            runtime = new VantaUiRuntime(buildRoot());
            runtime.setVector(true);
            runtime.setScale((float) VantaClientPreferences.get().uiScale);
            runtime.setZoom(zoom());
            runtime.setMaxViewportSize(MAX_WIDTH, MAX_HEIGHT);
            runtime.layout(font, width, height);
            if (searchNode != null) runtime.focus(searchNode);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    private float zoom() {
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        if (!Float.isFinite(guiScale) || guiScale <= 0) guiScale = 1.0f;
        float userScale = (float) VantaClientPreferences.get().uiScale;
        if (!Float.isFinite(userScale) || userScale <= 0) userScale = 1.0f;
        float fit = Math.min(width * guiScale * 0.80f / MAX_WIDTH, height * guiScale * 0.78f / MAX_HEIGHT) / userScale;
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
        VantaUiNode bar = VantaUiNode.row(10, 18).height(72).align(VantaUiNode.Alignment.CENTER);
        bar.add(MenuComponents.iconButton(MenuIcons.Icon.ARROW_LEFT, "Back to chat", true, this::onClose));
        bar.add(VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            MenuTheme.text(g, f, "Search chat", x + 6, y + h / 2 - 8, MenuTheme.ink(), MenuTheme.FONT_HEADING);
            MenuTheme.text(g, f, MenuTheme.fit(f, "Click a line to copy it. Wrap the search in /slashes/ for a regular expression.",
                    w - 12, MenuTheme.FONT_SMALL), x + 6, y + h / 2 + 16, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }).flex(1).height(48));
        bar.add(MenuComponents.iconButton(MenuIcons.Icon.CLOSE, "Close", true, this::onClose));
        page.add(bar);

        VantaUiNode body = VantaUiNode.column(10, 18).flex(1);
        VantaUiNode box = VantaUiNode.row(0, 0).height(42).align(VantaUiNode.Alignment.CENTER)
                .background(MenuTheme.field()).radius(13).border(MenuTheme.alpha(MenuTheme.accent(), 230));
        box.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                MenuIcons.draw(g, MenuIcons.Icon.SEARCH, x + 12, y + (h - 18) / 2, 18, MenuTheme.textDim())).width(42));
        searchNode = VantaUiNode.textField("Search chat", () -> query, value -> {
            query = value;
            dirty = true;
        }, 80).menuStyle().height(42).flex(1);
        box.add(searchNode);
        body.add(box);

        boolean invalid = ChatLog.isInvalidPattern(query);
        String summary = invalid ? "That regular expression is not valid."
                : results.isEmpty() ? (ChatLog.size() == 0 ? "No chat has been received yet." : "No lines match.")
                : results.size() >= RESULT_LIMIT ? "Showing the newest " + RESULT_LIMIT + " matches."
                : results.size() + (results.size() == 1 ? " line" : " lines");
        int summaryColor = invalid ? 0xFFEF6B6B : MenuTheme.textDim();
        body.add(VantaUiNode.canvas((g, f, x, y, w, h, st) ->
                MenuTheme.text(g, f, summary, x + 4, y + h / 2, summaryColor, MenuTheme.FONT_SMALL)).height(18));

        VantaUiNode list = VantaUiNode.column(2, 4).flex(1).scrollable();
        for (ChatLog.Entry entry : results) list.add(row(entry));
        body.add(list);

        VantaUiNode footer = VantaUiNode.row(10, 0).height(40);
        footer.add(VantaUiNode.spacer(1).flex(1));
        footer.add(VantaUiNode.button("Copy all results", this::copyAll)
                .enabled(!results.isEmpty()).width(170));
        body.add(footer);
        page.add(body);
        shell.add(page);
        return shell;
    }

    private VantaUiNode row(ChatLog.Entry entry) {
        String time = formatTime(entry);
        String badge = entry.repeats() > 1 ? "x" + entry.repeats() : "";
        return VantaUiNode.canvas((g, f, x, y, w, h, st) -> {
            if (st.hovered()) MenuTheme.fill(g, x, y, w, h, 8, MenuTheme.alpha(MenuTheme.wash(), 22));
            MenuTheme.text(g, f, time, x + 10, y + h / 2, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
            int textX = x + 10 + MenuTheme.width(f, "00:00:00", MenuTheme.FONT_SMALL) + 14;
            int badgeW = badge.isEmpty() ? 0 : MenuTheme.width(f, badge, MenuTheme.FONT_SMALL) + 18;
            MenuTheme.text(g, f, MenuTheme.fit(f, entry.text(), Math.max(20, x + w - textX - badgeW - 10),
                    MenuTheme.FONT_UI), textX, y + h / 2, MenuTheme.ink(), MenuTheme.FONT_UI);
            if (!badge.isEmpty()) {
                int bx = x + w - badgeW - 8;
                MenuTheme.fill(g, bx, y + (h - 20) / 2, badgeW, 20, 10, MenuTheme.alpha(MenuTheme.accent(), 48));
                MenuTheme.text(g, f, badge, bx + 9, y + h / 2, MenuTheme.lift(MenuTheme.accent(), 0.45f),
                        MenuTheme.FONT_SMALL);
            }
        }).height(30).tooltip("Click to copy").onClick(() -> copy(entry.text(), "Chat line copied."));
    }

    private static String formatTime(ChatLog.Entry entry) {
        return Instant.ofEpochMilli(entry.time()).atZone(ZoneId.systemDefault()).format(TIME);
    }

    private void copyAll() {
        StringBuilder text = new StringBuilder();
        for (int i = results.size() - 1; i >= 0; i--) {
            ChatLog.Entry entry = results.get(i);
            if (text.length() > 0) text.append('\n');
            text.append('[').append(formatTime(entry)).append("] ").append(entry.text());
        }
        copy(text.toString(), results.size() + (results.size() == 1 ? " line copied." : " lines copied."));
    }

    private void copy(String text, String message) {
        minecraft.keyboardHandler.setClipboard(text);
        VantaNotificationManager.success("Copied", message);
    }

    @Override
    public void tick() {
        super.tick();
        if (dirty) {
            dirty = false;
            rebuildUi();
        }
        if (runtime != null) runtime.tick();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        VantaFonts.warmStep(graphics, font, (float) minecraft.getWindow().getGuiScale());
        VantaCompose.renderScrim(graphics, width, height);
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

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
