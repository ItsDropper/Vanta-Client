package name.vantaclient.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.client.gui.VantaText.Weight;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import name.vantaclient.client.gui.lobby.VantaLobbyBackdrop;
import name.vantaclient.client.gui.lobby.VantaLobbyScene;
import name.vantaclient.client.gui.menu.MenuIcons;
import name.vantaclient.client.gui.nvg.Vg;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractSliderButton;
import name.vantaclient.mixin.accessor.SliderAccessor;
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
    private final List<Float> rowY = new ArrayList<>();
    private final List<Float> hover = new ArrayList<>();
    private final List<Float> toggle = new ArrayList<>();
    private final List<float[]> headings = new ArrayList<>(); // {y offset, section index}
    private float doneHover;
    private int colW;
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
    protected void drawSide(GuiGraphicsExtractor g, int x, int y, int w, int h, float alpha) {}

    // ------------------------------------------------------------------ layout

    private static final int ROW_H = 34;

    @Override
    protected void init() {
        computeFrame();
        buildTab();
    }

    private void computeFrame() {
        hasSide = sideWidth > 0 && width >= 700;
        boolean wide = maxColumns >= 2 && width >= 1000;
        int inner = wide ? 800 : 500;
        cardW = Math.min(width - 16, inner + 36 + (hasSide ? sideWidth + 14 : 0));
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
        rowY.clear();
        colIndex.clear();
        hover.clear();
        toggle.clear();
        headings.clear();
        scroll = 0;
        scrollTarget = 0;
        int columns = viewW >= 640 ? 2 : 1;
        int gap = 10;
        colW = (viewW - 10 - gap * (columns - 1)) / columns;
        float y = 4;
        List<Section> sections = tabs.get(tab).sections();
        for (int s = 0; s < sections.size(); s++) {
            Section section = sections.get(s);
            if (!section.title().isEmpty()) {
                headings.add(new float[]{y, s});
                y += 24;
            }
            int index = 0;
            for (Supplier<AbstractWidget> supplier : section.controls()) {
                AbstractWidget widget = supplier.get();
                widgets.add(widget);
                addWidget(widget);
                rowY.add(y);
                // Column is stored in the high bits of the hover slot index by position order.
                colIndex.add(index % columns);
                hover.add(0.0f);
                toggle.add(isOn(widget) ? 1.0f : 0.0f);
                if (index % columns == columns - 1) y += ROW_H + 6;
                index++;
            }
            if (index % columns != 0) y += ROW_H + 6;
            y += 8;
        }
        contentHeight = y;
    }

    private final List<Integer> colIndex = new ArrayList<>();

    private static String valueOf(AbstractWidget widget) {
        String text = widget.getMessage().getString();
        int split = text.lastIndexOf(": ");
        return split < 0 ? "" : text.substring(split + 2);
    }

    private static String captionOf(AbstractWidget widget) {
        String text = widget.getMessage().getString();
        int split = text.lastIndexOf(": ");
        return split < 0 ? text : text.substring(0, split);
    }

    private static boolean isSwitch(AbstractWidget widget) {
        String value = valueOf(widget);
        return value.equals(Component.translatable("options.on").getString())
                || value.equals(Component.translatable("options.off").getString());
    }

    private static boolean isOn(AbstractWidget widget) {
        return valueOf(widget).equals(Component.translatable("options.on").getString());
    }

    private float maxScroll() {
        return Math.max(0, contentHeight - viewH);
    }

    private int doneX() { return cardX + cardW - 118 - 18; }
    private int doneY() { return cardY + cardH - FOOTER + 8; }

    // ------------------------------------------------------------------ render

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1_000_000_000.0f);
        lastNanos = now;
        float blend = 1.0f - (float) Math.exp(-dt * 16.0f);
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
            name.vantaclient.client.gui.menu.MenuTheme.halo(graphics, cardX, cy, cardW, cardH, 22, tint);
            VantaUiTheme.fillSquircle(graphics, cardX, cy, cardW, cardH, 22, VantaText.withAlpha(0xFF0F1012, 0.92f * a));
            VantaUiTheme.outlineSquircle(graphics, cardX, cy, cardW, cardH, 22, VantaText.withAlpha(0xFFFFFFFF, 0.10f * a));
            name.vantaclient.client.gui.menu.MenuTheme.shine(graphics, cardX, cy, cardW, cardH, 22, tint, mouseX, mouseY);

            int badge = 34;
            int bx = cardX + 18;
            int by = cy + 12;
            Vg.glow(graphics, bx, by, badge, badge, 11, 26, VantaText.withAlpha(tint, 0.6f * a));
            VantaUiTheme.fillSquircle(graphics, bx, by, badge, badge, 11, VantaText.withAlpha(tint, 0.20f * a));
            VantaUiTheme.outlineSquircle(graphics, bx, by, badge, badge, 11, VantaText.withAlpha(tint, 0.55f * a));
            MenuIcons.draw(graphics, icon, bx + 8, by + 8, 18, VantaText.withAlpha(tint, a));
            VantaText.draw(graphics, heading, bx + badge + 12, by + 10, 20, VantaText.withAlpha(0xFFFFFFFF, a), Weight.BOLD);
            VantaText.draw(graphics, hint, bx + badge + 12, by + 28, 11, VantaText.withAlpha(0xFF8E9BB1, a), Weight.REGULAR);

            if (tabs.size() > 1) renderTabs(graphics, a, dt, mouseX, mouseY);

            Vg.scissorPush(graphics, viewX - 6, viewY, viewX + viewW + 8, viewY + viewH);
            List<Section> sections = tabs.get(tab).sections();
            for (float[] h : headings) {
                float y = viewY + h[0] - scroll + slide;
                String title = sections.get((int) h[1]).title();
                VantaText.draw(graphics, title, viewX, y + 9, 12, VantaText.withAlpha(tint, a), Weight.BOLD);
                int tw = VantaText.width(title, 12, Weight.BOLD);
                VantaUiTheme.fillSquircle(graphics, viewX + tw + 8, Math.round(y + 9), Math.max(0, viewW - tw - 18), 1, 0,
                        VantaText.withAlpha(0xFFFFFFFF, 0.10f * a));
            }
            int columns = viewW >= 640 ? 2 : 1;
            for (int i = 0; i < widgets.size(); i++) {
                AbstractWidget widget = widgets.get(i);
                int rx = viewX + colIndex.get(i) * (colW + 10);
                int ry = Math.round(viewY + rowY.get(i) - scroll);
                boolean slider = widget instanceof AbstractSliderButton;
                boolean over = mouseY >= viewY && mouseY < viewY + viewH
                        && mouseX >= rx && mouseX < rx + colW && mouseY >= ry && mouseY < ry + ROW_H;
                float target = over && widget.active ? 1.0f : 0.0f;
                float hv = hover.get(i) + (target - hover.get(i)) * blend;
                hover.set(i, hv);
                int zoneW = slider ? Math.min(220, colW / 2) : colW;
                int zoneX = slider ? rx + colW - zoneW - 12 : rx;
                // The vanilla widget is only the logic: it takes the clicks, Vanta draws it.
                widget.setX(zoneX);
                widget.setY(slider ? ry + (ROW_H - 22) / 2 : ry);
                widget.setWidth(slider ? zoneW : colW);
                widget.setHeight(slider ? 22 : ROW_H);
                drawRow(graphics, widget, i, rx, ry + slide, colW, a, hv, zoneX, zoneW, slider);
            }
            Vg.scissorPop();
            if (maxScroll() > 0) {
                int trackH = viewH - 8;
                int thumbH = Math.max(18, Math.round(trackH * viewH / contentHeight));
                int thumbY = viewY + 4 + Math.round((trackH - thumbH) * (scroll / maxScroll()));
                VantaUiTheme.fillSquircle(graphics, viewX + viewW + 4, thumbY, 3, thumbH, 1,
                        VantaText.withAlpha(tint, 0.55f * a));
            }
            if (hasSide) {
                int sy = cy + HEADER + (tabs.size() > 1 ? TAB_BAR : 0);
                Vg.glow(graphics, sideX, sy + 8, sideWidth, viewH - 10, 14, 24, VantaText.withAlpha(0xFF000000, 0.6f * a));
                VantaUiTheme.fillSquircle(graphics, sideX, sy + 2, sideWidth, viewH - 4, 14, VantaText.withAlpha(0xFF18191B, 0.85f * a));
                VantaUiTheme.outlineSquircle(graphics, sideX, sy + 2, sideWidth, viewH - 4, 14, VantaText.withAlpha(0xFFFFFFFF, 0.08f * a));
                drawSide(graphics, sideX + 12, sy + 14, sideWidth - 24, viewH - 28, a);
            }
            // Done
            boolean overDone = mouseX >= doneX() && mouseX < doneX() + 118 && mouseY >= doneY() && mouseY < doneY() + 26;
            doneHover += ((overDone ? 1.0f : 0.0f) - doneHover) * blend;
            int dy = doneY() + slide;
            Vg.glow(graphics, doneX(), dy + 3, 118, 23, 13, 22,
                    VantaText.withAlpha(tint, (0.5f + 0.4f * doneHover) * a));
            VantaUiTheme.fillSquircle(graphics, doneX(), dy, 118, 26, 13,
                    VantaText.withAlpha(VantaText.mix(tint, 0xFFFFFFFF, 0.15f * doneHover), 0.9f * a));
            VantaText.drawCentered(graphics, "Done", doneX() + 59, dy + 13, 13, VantaText.withAlpha(0xFF0E0F11, a), Weight.BOLD);
        } finally {
            Vg.exit();
        }
    }

    private void drawRow(GuiGraphicsExtractor g, AbstractWidget widget, int i, int x, int y, int w, float a, float hv,
                         int zoneX, int zoneW, boolean slider) {
        boolean active = widget.active;
        VantaUiTheme.fillSquircle(g, x, y, w, ROW_H, 11,
                VantaText.withAlpha(VantaText.mix(0xFF1A1B1D, tint, 0.10f * hv), (0.80f + 0.1f * hv) * a));
        VantaUiTheme.outlineSquircle(g, x, y, w, ROW_H, 11,
                VantaText.withAlpha(VantaText.mix(0xFFFFFFFF, tint, hv), (0.07f + 0.35f * hv) * a));
        float textA = active ? 1.0f : 0.45f;
        String caption = captionOf(widget);
        String value = valueOf(widget);
        int room = slider ? zoneX - (x + 14) - 8 : w - 28 - 90;
        VantaText.draw(g, VantaText.fit(caption, 13, Weight.MEDIUM, Math.max(40, room)), x + 14, y + ROW_H / 2.0f, 13,
                VantaText.withAlpha(0xFFFFFFFF, a * textA), Weight.MEDIUM);
        if (slider) {
            double v = Math.max(0.0, Math.min(1.0, ((SliderAccessor) widget).vanta$value()));
            int valueW = Math.max(52, Math.min(106, VantaText.width(value, 12, Weight.MEDIUM) + 2));
            int trackX = zoneX;
            int trackW = zoneW - valueW - 6;
            int ty = y + ROW_H / 2 - 3;
            VantaUiTheme.fillSquircle(g, trackX, ty, trackW, 6, 3, VantaText.withAlpha(0xFF2B2C2E, a));
            int knobX = trackX + (int) Math.round((trackW - 14) * v); // stays inside the track, off the value
            int fill = knobX + 7 - trackX;
            VantaUiTheme.fillSquircle(g, trackX, ty, fill, 6, 3, VantaText.withAlpha(tint, (0.75f + 0.25f * hv) * a * textA));
            VantaUiTheme.fillSquircle(g, knobX, y + ROW_H / 2 - 7, 14, 14, 7, VantaText.withAlpha(0xFFFFFFFF, a * textA));
            VantaText.draw(g, VantaText.fit(value, 12, Weight.MEDIUM, valueW), trackX + trackW + 6 + valueW
                            - VantaText.width(VantaText.fit(value, 12, Weight.MEDIUM, valueW), 12, Weight.MEDIUM),
                    y + ROW_H / 2.0f, 12, VantaText.withAlpha(tint, a * textA), Weight.MEDIUM);
        } else if (isSwitch(widget)) {
            float t = toggle.get(i) + ((isOn(widget) ? 1.0f : 0.0f) - toggle.get(i)) * 0.25f;
            toggle.set(i, t);
            int sw = 38;
            int sx = x + w - sw - 14;
            int sy = y + ROW_H / 2 - 9;
            VantaUiTheme.fillSquircle(g, sx, sy, sw, 18, 9, VantaText.withAlpha(VantaText.mix(0xFF333436, tint, t), a * textA));
            VantaUiTheme.fillSquircle(g, sx + 2 + Math.round((sw - 18) * t), sy + 2, 14, 14, 7, VantaText.withAlpha(0xFFFFFFFF, a * textA));
        } else {
            String shown = VantaText.fit(value.isEmpty() ? "Open" : value, 12, Weight.MEDIUM, 120);
            int cw = VantaText.width(shown, 12, Weight.MEDIUM) + 24;
            int cx = x + w - cw - 12;
            VantaUiTheme.fillSquircle(g, cx, y + 6, cw, ROW_H - 12, 9,
                    VantaText.withAlpha(VantaText.mix(0xFF252628, tint, 0.18f + 0.2f * hv), a * textA));
            VantaText.drawCentered(g, shown, cx + cw / 2.0f, y + ROW_H / 2.0f, 12, VantaText.withAlpha(0xFFFFFFFF, a * textA), Weight.MEDIUM);
        }
    }

    private int tabWidth(String name) {
        return VantaText.width(name, 12, Weight.MEDIUM) + 26;
    }

    private void renderTabs(GuiGraphicsExtractor g, float a, float dt, int mouseX, int mouseY) {
        float blend = 1.0f - (float) Math.exp(-dt * 16.0f);
        int x = cardX + 18;
        int y = cardY + HEADER - 2;
        for (int i = 0; i < tabs.size(); i++) {
            String name = tabs.get(i).name();
            int w = tabWidth(name);
            boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 22;
            float target = i == tab ? 1.0f : over ? 0.5f : 0.0f;
            tabHover[i] += (target - tabHover[i]) * blend;
            float t = tabHover[i];
            VantaUiTheme.fillSquircle(g, x, y, w, 22, 11, VantaText.withAlpha(VantaText.mix(0xFF1A1B1D, tint, 0.35f * t), (0.6f + 0.3f * t) * a));
            VantaUiTheme.outlineSquircle(g, x, y, w, 22, 11, VantaText.withAlpha(VantaText.mix(0xFFFFFFFF, tint, t), (0.10f + 0.5f * t) * a));
            VantaText.drawCentered(g, name, x + w / 2.0f, y + 11, 12, VantaText.withAlpha(0xFFFFFFFF, a), Weight.MEDIUM);
            x += w + 6;
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && event.x() >= doneX() && event.x() < doneX() + 118
                && event.y() >= doneY() && event.y() < doneY() + 26) {
            onClose();
            return true;
        }
        if (tabs.size() > 1 && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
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
        if (event.y() < viewY || event.y() > viewY + viewH) return false;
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

    /** The vanilla screen this page stands in for, so closing does what closing it would. */
    private Screen replaced;

    void replaces(Screen vanilla) {
        replaced = vanilla;
    }

    /** Recreates the rows from the current option values, keeping the scroll position. */
    void refresh() {
        float at = scrollTarget;
        buildTab();
        scroll = scrollTarget = at;
    }

    @Override
    public void removed() {
        // Vanilla saves here, and the video screen also reloads textures after a mipmap change.
        if (replaced != null) replaced.removed();
        else Minecraft.getInstance().options.save();
        super.removed();
    }

    @Override
    public void onClose() {
        for (AbstractWidget widget : widgets) {
            if (widget instanceof OptionInstance.OptionInstanceSliderButton<?> slider) slider.applyUnsavedValue();
        }
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
