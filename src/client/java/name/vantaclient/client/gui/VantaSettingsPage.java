package name.vantaclient.client.gui;

import name.vantaclient.client.gui.VantaText.Weight;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import name.vantaclient.client.gui.lobby.VantaLobbyBackdrop;
import name.vantaclient.client.gui.lobby.VantaLobbyScene;
import name.vantaclient.client.gui.menu.MenuIcons;
import name.vantaclient.client.gui.nvg.Vg;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * A Vanta settings page: NanoVG card, header, tabs and section headings around the game's own
 * option widgets, so every setting keeps working exactly as in vanilla. Pages differ by layout:
 * an optional side panel, tabs, or a card pinned to the right so the lobby avatar stays visible.
 */
public class VantaSettingsPage extends Screen implements VantaCompose.Screen, VantaLobbyBackdrop {
    public record Section(String title, List<Supplier<AbstractWidget>> controls) {}

    public record Tab(String name, List<Section> sections) {}

    private static final int HEADER = 58;
    private static final int FOOTER = 42;
    private static final int TAB_BAR = 28;

    protected final Screen parent;
    protected final String heading;
    protected final String hint;
    protected final MenuIcons.Icon icon;
    protected final int tint;
    private final List<Tab> tabs;
    private final int sideWidth;
    private final boolean pinRight;
    private final int maxColumns;

    private final List<AbstractWidget> widgets = new ArrayList<>();
    private final List<float[]> headings = new ArrayList<>(); // {y offset, section index}
    private int tab;
    private float scroll;
    private float scrollTarget;
    private float contentHeight;
    private float intro;
    private float[] tabHover = new float[8];
    private long lastNanos;
    private int cardX, cardY, cardW, cardH, viewX, viewY, viewW, viewH, sideX;
    private boolean hasSide;

    public VantaSettingsPage(Screen parent, String heading, String hint, MenuIcons.Icon icon, int tint,
                             List<Tab> tabs, int sideWidth, boolean pinRight, int maxColumns) {
        super(Component.literal(heading));
        this.parent = parent;
        this.heading = heading;
        this.hint = hint;
        this.icon = icon;
        this.tint = tint;
        this.tabs = tabs;
        this.sideWidth = sideWidth;
        this.pinRight = pinRight;
        this.maxColumns = maxColumns;
    }

    /** Side panel hook: draws inside (x, y, w, h) in NanoVG. */
    protected void drawSide(GuiGraphics g, int x, int y, int w, int h, float alpha) {}

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        widgets.clear();
        headings.clear();
        Button done = Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(0, 0, 120, 22).build();
        addRenderableWidget(done);
        computeFrame();
        done.setX(cardX + cardW - 120 - 16);
        done.setY(cardY + cardH - FOOTER + 10);
        buildTab();
    }

    private void computeFrame() {
        hasSide = sideWidth > 0 && width >= 640;
        int wanted = (maxColumns >= 2 ? 520 : 360) + (hasSide ? sideWidth + 14 : 0);
        cardW = Math.min(width - 16, wanted + 36);
        cardH = height - 24;
        cardY = 12;
        cardX = pinRight ? width - cardW - Math.max(8, width / 14) : (width - cardW) / 2;
        int tabBar = tabs.size() > 1 ? TAB_BAR : 0;
        viewX = cardX + 18;
        viewY = cardY + HEADER + tabBar;
        viewW = cardW - 36 - (hasSide ? sideWidth + 14 : 0);
        viewH = cardH - HEADER - tabBar - FOOTER;
        sideX = viewX + viewW + 14;
    }

    private void buildTab() {
        for (AbstractWidget old : widgets) removeWidget(old);
        widgets.clear();
        headings.clear();
        scroll = 0;
        scrollTarget = 0;
        int columns = viewW >= 340 && maxColumns >= 2 ? 2 : 1;
        int gap = 8;
        int colW = (viewW - 10 - gap * (columns - 1)) / columns;
        float y = 4;
        List<Section> sections = tabs.get(tab).sections();
        for (int s = 0; s < sections.size(); s++) {
            Section section = sections.get(s);
            if (!section.title().isEmpty()) {
                headings.add(new float[]{y, s});
                y += 22;
            }
            int index = 0;
            for (Supplier<AbstractWidget> supplier : section.controls()) {
                AbstractWidget widget = supplier.get();
                widget.setWidth(colW);
                widget.setHeight(22);
                widget.setX(viewX + (index % columns) * (colW + gap));
                widget.setY(Math.round(y));
                widgets.add(widget);
                addWidget(widget);
                if (index % columns == columns - 1) y += 28;
                index++;
            }
            if (index % columns != 0) y += 28;
            y += 8;
        }
        contentHeight = y;
        // Remember base positions in the widget's own y; scrolling offsets are applied per frame.
        baseY.clear();
        for (AbstractWidget widget : widgets) baseY.add(widget.getY());
    }

    private final List<Integer> baseY = new ArrayList<>();

    private float maxScroll() {
        return Math.max(0, contentHeight - viewH);
    }

    // ------------------------------------------------------------------ render

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1_000_000_000.0f);
        lastNanos = now;
        intro += (1.0f - intro) * (1.0f - (float) Math.exp(-dt * 9.0f));
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
        scroll += (scrollTarget - scroll) * (1.0f - (float) Math.exp(-dt * 18.0f));
        if (Math.abs(scroll - scrollTarget) < 0.05f) scroll = scrollTarget;
        VantaLobbyScene.update(mouseX, mouseY, width, height);

        float a = intro;
        int slide = Math.round((1.0f - a) * 10);
        Vg.enter();
        try {
            VantaWidgetStyle.renderBackdrop(graphics, width, height);
            int cy = cardY + slide;
            VantaUiTheme.fillSquircle(graphics, cardX - 2, cy + 6, cardW + 4, cardH + 2, 24,
                    VantaText.withAlpha(0xFF000000, 0.28f * a));
            VantaUiTheme.fillSquircle(graphics, cardX, cy, cardW, cardH, 22, VantaText.withAlpha(0xFF0A1018, 0.90f * a));
            VantaUiTheme.outlineSquircle(graphics, cardX, cy, cardW, cardH, 22, VantaText.withAlpha(0xFFFFFFFF, 0.10f * a));
            // Tint wash along the top edge of the card.
            VantaUiTheme.fillSquircle(graphics, cardX + 22, cy, cardW - 44, 2, 1, VantaText.withAlpha(tint, 0.9f * a));

            int badge = 34;
            int bx = cardX + 18;
            int by = cy + 12;
            VantaUiTheme.fillSquircle(graphics, bx, by, badge, badge, 11, VantaText.withAlpha(tint, 0.20f * a));
            VantaUiTheme.outlineSquircle(graphics, bx, by, badge, badge, 11, VantaText.withAlpha(tint, 0.55f * a));
            MenuIcons.draw(graphics, icon, bx + 8, by + 8, 18, VantaText.withAlpha(tint, a));
            VantaText.draw(graphics, heading, bx + badge + 12, by + 10, 20, VantaText.withAlpha(0xFFFFFFFF, a), Weight.BOLD);
            VantaText.draw(graphics, hint, bx + badge + 12, by + 28, 11, VantaText.withAlpha(0xFF8E9BB1, a), Weight.REGULAR);

            if (tabs.size() > 1) renderTabs(graphics, a, dt, mouseX, mouseY);

            List<Section> sections = tabs.get(tab).sections();
            for (float[] h : headings) {
                float y = viewY + h[0] - scroll + slide;
                if (y < viewY - 4 || y > viewY + viewH - 8) continue;
                String title = sections.get((int) h[1]).title();
                VantaText.draw(graphics, title, viewX, y + 8, 12, VantaText.withAlpha(tint, a), Weight.BOLD);
                int tw = VantaText.width(title, 12, Weight.BOLD);
                VantaUiTheme.fillSquircle(graphics, viewX + tw + 8, Math.round(y + 8), Math.max(0, viewW - tw - 18), 1, 0,
                        VantaText.withAlpha(0xFFFFFFFF, 0.10f * a));
            }
            if (maxScroll() > 0) {
                int trackH = viewH - 8;
                int thumbH = Math.max(18, Math.round(trackH * viewH / contentHeight));
                int thumbY = viewY + 4 + Math.round((trackH - thumbH) * (scroll / maxScroll()));
                VantaUiTheme.fillSquircle(graphics, viewX + viewW + 2, thumbY, 3, thumbH, 1,
                        VantaText.withAlpha(tint, 0.55f * a));
            }
            if (hasSide) {
                int sy = cy + HEADER + (tabs.size() > 1 ? TAB_BAR : 0);
                VantaUiTheme.fillSquircle(graphics, sideX, sy + 2, sideWidth, viewH - 4, 14, VantaText.withAlpha(0xFF111925, 0.80f * a));
                VantaUiTheme.outlineSquircle(graphics, sideX, sy + 2, sideWidth, viewH - 4, 14, VantaText.withAlpha(0xFFFFFFFF, 0.08f * a));
                drawSide(graphics, sideX + 12, sy + 14, sideWidth - 24, viewH - 28, a);
            }
        } finally {
            Vg.exit();
        }

        // Option widgets: clipped to the scrolling viewport.
        graphics.enableScissor(viewX - 4, viewY, viewX + viewW + 6, viewY + viewH);
        for (int i = 0; i < widgets.size(); i++) {
            AbstractWidget widget = widgets.get(i);
            widget.setY(Math.round(viewY + baseY.get(i) - scroll));
            boolean inView = widget.getY() + widget.getHeight() > viewY && widget.getY() < viewY + viewH;
            widget.visible = inView;
            if (inView) widget.render(graphics, mouseX, mouseY, partialTick);
        }
        graphics.disableScissor();
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private int tabWidth(String name) {
        return VantaText.width(name, 12, Weight.MEDIUM) + 26;
    }

    private void renderTabs(GuiGraphics g, float a, float dt, int mouseX, int mouseY) {
        float blend = 1.0f - (float) Math.exp(-dt * 16.0f);
        int x = cardX + 18;
        int y = cardY + HEADER - 2;
        for (int i = 0; i < tabs.size(); i++) {
            String name = tabs.get(i).name();
            int w = tabWidth(name);
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 22;
            float target = i == tab ? 1.0f : hover ? 0.5f : 0.0f;
            tabHover[i] += (target - tabHover[i]) * blend;
            float t = tabHover[i];
            VantaUiTheme.fillSquircle(g, x, y, w, 22, 11, VantaText.withAlpha(VantaText.mix(0xFF141B27, tint, 0.35f * t), (0.6f + 0.3f * t) * a));
            VantaUiTheme.outlineSquircle(g, x, y, w, 22, 11, VantaText.withAlpha(VantaText.mix(0xFFFFFFFF, tint, t), (0.10f + 0.5f * t) * a));
            VantaText.drawCentered(g, name, x + w / 2.0f, y + 11, 12, VantaText.withAlpha(0xFFFFFFFF, a), Weight.MEDIUM);
            x += w + 6;
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (tabs.size() > 1 && event.button() == 0) {
            int x = cardX + 18;
            int y = cardY + HEADER - 2;
            for (int i = 0; i < tabs.size(); i++) {
                int w = tabWidth(tabs.get(i).name());
                if (event.x() >= x && event.x() < x + w && event.y() >= y && event.y() < y + 22) {
                    if (i != tab) {
                        tab = i;
                        buildTab();
                    }
                    return true;
                }
                x += w + 6;
            }
        }
        // Widgets scrolled out of the viewport must not take clicks.
        if (event.y() < viewY || event.y() > viewY + viewH) {
            for (var child : children()) {
                if (child instanceof AbstractWidget widget && widgets.contains(widget)) continue;
                if (child.mouseClicked(event, doubleClick)) {
                    setFocused(child);
                    return true;
                }
            }
            return false;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll() > 0) {
            scrollTarget -= (float) scrollY * 30.0f;
            scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void removed() {
        Minecraft.getInstance().options.save();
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
