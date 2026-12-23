package name.vantaclient.client.gui;

import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import name.vantaclient.client.gui.menu.MenuIcons;
import name.vantaclient.client.gui.VantaText.Weight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Vanta's pause menu. The vanilla buttons stay in place as the real, focusable controls (so every
 * action and other mods' additions keep working); this class lays them out in one compact card and
 * paints them. The first button is the primary action, the last one is the destructive exit, and
 * everything between sits in a two-column grid.
 */
public final class VantaPauseUi implements Renderable {
    private static final Identifier MARK = Identifier.fromNamespaceAndPath("vanta", "textures/gui/title/mark_small.png");
    private static final VantaUiTheme THEME = new VantaUiTheme();
    private static final Set<Object> OWNED = Collections.newSetFromMap(new WeakHashMap<>());

    private static final Identifier SCRIM_TOP = Identifier.fromNamespaceAndPath("vanta", "textures/gui/title/scrim_top.png");

    private enum Kind { PRIMARY, NORMAL, DANGER }

    private static final class Entry {
        final AbstractButton button;
        final String label;
        final Kind kind;
        final MenuIcons.Icon icon;
        boolean wide;
        float hover;

        Entry(AbstractButton button, String label, Kind kind, MenuIcons.Icon icon) {
            this.button = button;
            this.label = label;
            this.kind = kind;
            this.icon = icon;
        }
    }

    private final Screen screen;
    private final List<Entry> entries = new ArrayList<>();
    private final String title;
    private final String subtitle;
    private int colX, colY, colW, headerH, pad;
    private int dividerY;
    private int cardX, cardY, cardWidth, cardTotal;
    private int placedX, placedY, placedW;
    private int lastLayoutWidth = -1;
    private int lastLayoutHeight = -1;
    private float scale = 1.0f;
    private long lastNanos = System.nanoTime();
    private float intro;

    private VantaPauseUi(Screen screen, List<AbstractButton> buttons, String subtitle) {
        this.screen = screen;
        this.title = subtitle.isEmpty() ? "Game menu" : subtitle;
        this.subtitle = Minecraft.getInstance().getSingleplayerServer() != null ? "Singleplayer"
                : Minecraft.getInstance().getCurrentServer() != null ? Minecraft.getInstance().getCurrentServer().ip : "";
        for (int i = 0; i < buttons.size(); i++) {
            AbstractButton button = buttons.get(i);
            Kind kind = i == 0 ? Kind.PRIMARY : (i == buttons.size() - 1 && buttons.size() > 1 ? Kind.DANGER : Kind.NORMAL);
            String label = button.getMessage().getString();
            if (label.endsWith("...")) label = label.substring(0, label.length() - 3);
            entries.add(new Entry(button, label, kind, iconFor(button.getMessage())));
            button.setMessage(Component.empty());
            OWNED.add(button);
        }
        layout();
    }

    private static MenuIcons.Icon iconFor(Component message) {
        String key = message.getContents() instanceof TranslatableContents translatable ? translatable.getKey() : "";
        return switch (key) {
            case "gui.advancements" -> MenuIcons.Icon.STAR;
            case "gui.stats" -> MenuIcons.Icon.GAUGE;
            case "menu.options" -> MenuIcons.Icon.SLIDERS;
            case "menu.sendFeedback", "menu.reportBugs" -> MenuIcons.Icon.INFO;
            case "menu.shareToLan" -> MenuIcons.Icon.SPARKLE;
            case "menu.playerReporting" -> MenuIcons.Icon.INFO;
            default -> MenuIcons.Icon.DOTS;
        };
    }

    /** Lets another Vanta layer take over painting a vanilla button. */
    public static void own(Object widget) {
        OWNED.add(widget);
    }

    /** True for vanilla buttons whose surface and label Vanta paints itself. */
    public static boolean owns(Object widget) {
        return OWNED.contains(widget);
    }

    public static VantaPauseUi create(Screen screen, List<AbstractButton> buttons, String subtitle) {
        return new VantaPauseUi(screen, buttons, subtitle);
    }

    private int s(float value) {
        return Math.round(value * scale);
    }

    /**
     * One centred glass card over a evenly dimmed world: world name, the primary "back to game"
     * action, a two-column grid of the other actions and the exit below a divider.
     */
    private void layout() {
        Vg.enter();
        try {
            layout0();
        } finally {
            Vg.exit();
        }
    }

    private void layout0() {
        int middle = Math.max(0, entries.size() - 2);
        int rows = (middle + 1) / 2;
        float requestedScale = Math.min(1.0f, Math.min(screen.height / 360.0f, screen.width / 560.0f));
        int designHeight = 16 + 56 + 48 + 10 + rows * 50 + (entries.size() > 1 ? 14 + 44 : 0) + 16;
        float verticalFit = Math.max(0.1f, (screen.height - 80.0f) / Math.max(1.0f, designHeight));
        scale = Math.max(0.1f, Math.min(requestedScale, verticalFit));
        pad = s(16);
        int cardW = Math.max(1, Math.min(s(400), Math.max(1, screen.width - s(24))));
        colW = cardW - pad * 2;
        headerH = s(56);
        int primaryH = s(48), tileH = s(44), gap = s(8);
        int exitH = entries.size() > 1 ? tileH : 0;
        int total = pad + headerH + primaryH + gap + rows * (tileH + gap)
                + (entries.size() > 1 ? s(14) + exitH : 0) + pad;
        cardTotal = total;
        cardX = (screen.width - cardW) / 2;
        colX = cardX + pad;
        int maximumTop = Math.max(0, screen.height - total - s(12));
        cardY = Math.min(maximumTop, Math.max(s(52), (screen.height - total) / 2));
        colY = cardY + pad;
        cardWidth = cardW;
        if (!entries.isEmpty()) {
            placedX = entries.get(0).button.getX();
            placedY = entries.get(0).button.getY();
            placedW = entries.get(0).button.getWidth();
        }
        lastLayoutWidth = screen.width;
        lastLayoutHeight = screen.height;
        int y = colY + headerH;
        int tileIndex = 0;
        int halfW = (colW - gap) / 2;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if (entry.kind == Kind.PRIMARY) {
                place(entry.button, colX, y, colW, primaryH);
                y += primaryH + gap;
            } else if (entry.kind == Kind.DANGER) {
                dividerY = y + s(5);
                y += s(14);
                place(entry.button, colX, y, colW, exitH);
            } else {
                boolean last = tileIndex == middle - 1;
                boolean wide = last && middle % 2 == 1;
                entry.wide = wide;
                int col = wide ? 0 : tileIndex % 2;
                int width = wide ? colW : halfW;
                place(entry.button, colX + col * (halfW + gap), y, width, tileH);
                if (wide || col == 1) y += tileH + gap;
                tileIndex++;
            }
        }
    }

    private static void place(AbstractButton button, int x, int y, int w, int h) {
        button.setX(x);
        button.setY(y);
        button.setWidth(w);
        button.setHeight(h);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        Vg.enter();
        try {
            render0(g, mouseX, mouseY, partialTick);
        } finally {
            Vg.exit();
        }
    }

    private void render0(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000.0f);
        lastNanos = now;
        float blend = 1.0f - (float) Math.exp(-dt * 16.0f);
        intro += (1.0f - intro) * (1.0f - (float) Math.exp(-dt * 10.0f));
        VantaFonts.warmStep(g, Minecraft.getInstance().font, (float) Minecraft.getInstance().getWindow().getGuiScale());
        // Vanilla re-runs repositionElements() when a screen is shown again, which puts the buttons back in
        // its own grid; lay them out again whenever that happened.
        boolean displaced = !entries.isEmpty() && (entries.get(0).button.getX() != placedX
                || entries.get(0).button.getY() != placedY || entries.get(0).button.getWidth() != placedW);
        if (lastLayoutWidth != screen.width || lastLayoutHeight != screen.height || displaced) layout();
        int accent = THEME.accent();
        float a = intro;
        int slide = Math.round((1.0f - a) * s(14));
        int w = screen.width, h = screen.height;

        // An even dim keeps the whole world visible while the card stays readable.
        Vg.fillGradient(g, 0, 0, w, h, VantaText.withAlpha(VantaUiTheme.surface(0xFF07080A), 0.50f * a), VantaText.withAlpha(VantaUiTheme.surface(0xFF07080A), 0.72f * a));
        if (Vg.surface()) {
            Vg.fillGradientRect(g, 0, 0, w, Math.min(h, s(120)), VantaText.withAlpha(VantaUiTheme.surface(0xB00A0B0D), a), VantaUiTheme.surface(0x000A0B0D));
        } else {
            g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, SCRIM_TOP, 0, 0, 0.0f, 0.0f, w, Math.min(h, s(120)), 4, 256, 4, 256,
                    VantaText.withAlpha(0xFFFFFFFF, a * 0.9f));
        }

        // Brand and player, top bar.
        int margin = s(28);
        int mark = s(24);
        if (!Vg.texture(g, MARK, margin, s(20), mark, mark, a)) {
            g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, MARK, margin, s(20), 0.0f, 0.0f, mark, mark, 96, 96, 96, 96,
                    VantaText.withAlpha(0xFFFFFFFF, a));
        }
        VantaText.draw(g, "Vanta", margin + mark + s(10), s(20) + mark / 2.0f, s(17), VantaText.withAlpha(VantaUiTheme.surface(0xFFFFFFFF), a), Weight.BOLD);
        String name = Minecraft.getInstance().getUser().getName();
        int accountWidth = Math.max(0, w - margin * 2 - s(72));
        if (accountWidth >= s(28)) {
            String shownName = VantaText.fit(name, s(13), Weight.MEDIUM, accountWidth);
            VantaText.draw(g, shownName, w - margin - VantaText.width(shownName, s(13), Weight.MEDIUM),
                    s(20) + mark / 2.0f, s(13), VantaText.withAlpha(VantaUiTheme.surface(0xFFCFCDC7), a), Weight.MEDIUM);
        }

        // Card: soft shadow, near-opaque glass, hairline edge.
        int cy = cardY + slide;
        VantaUiTheme.fillSquircle(g, cardX - s(2), cy + s(6), cardWidth + s(4), cardTotal + s(2), s(24),
                VantaText.withAlpha(VantaUiTheme.surface(0xFF000000), 0.28f * a));
        VantaUiTheme.fillSquircle(g, cardX, cy, cardWidth, cardTotal, s(22), VantaText.withAlpha(VantaUiTheme.surface(0xFF0F1012), 0.90f * a));
        VantaUiTheme.outlineSquircle(g, cardX, cy, cardWidth, cardTotal, s(22), VantaText.withAlpha(VantaUiTheme.surface(0xFFFFFFFF), 0.10f * a));

        int x = colX, y = colY + slide;
        boolean hasSub = !subtitle.isEmpty();
        float titleY = hasSub ? y + s(16) : y + s(28);
        VantaText.draw(g, VantaText.fit(title, s(20), Weight.BOLD, colW), x, titleY, s(20),
                VantaText.withAlpha(VantaUiTheme.surface(0xFFFFFFFF), a), Weight.BOLD);
        if (hasSub) {
            int dot = s(7);
            VantaUiTheme.fillSquircle(g, x, y + s(38) - dot / 2, dot, dot, dot / 2, VantaText.withAlpha(accent, a));
            VantaText.draw(g, VantaText.fit(subtitle, s(12), Weight.REGULAR, colW - dot - s(8)), x + dot + s(8), y + s(38), s(12),
                    VantaText.withAlpha(VantaUiTheme.surface(0xFFA3AFC3), a), Weight.REGULAR);
        }
        if (entries.size() > 1) Vg.fill(g, x, dividerY + slide, x + colW, dividerY + slide + 1, VantaText.withAlpha(VantaUiTheme.surface(0xFFFFFFFF), 0.08f * a));

        for (Entry entry : entries) {
            AbstractButton b = entry.button;
            float target = b.active && (b.isHovered() || b.isFocused()) ? 1.0f : 0.0f;
            entry.hover += (target - entry.hover) * blend;
            if (Math.abs(target - entry.hover) < 0.01f) entry.hover = target;
            int bx = b.getX(), by = b.getY() + slide, bw = b.getWidth(), bh = b.getHeight();
            if (entry.kind == Kind.PRIMARY) {
                int fill = VantaText.mix(accent, VantaUiTheme.surface(0xFFFFFFFF), 0.16f * entry.hover);
                VantaUiTheme.fillSquircle(g, bx, by, bw, bh, s(14), VantaText.withAlpha(fill, a));
                VantaText.drawCentered(g, VantaText.fit(entry.label, s(15), Weight.BOLD, bw - s(96)), bx + bw / 2.0f,
                        by + bh / 2.0f, s(15), VantaText.withAlpha(VantaUiTheme.surface(0xFFFFFFFF), a), Weight.BOLD);
                int capW = VantaText.width("Esc", s(11), Weight.MEDIUM) + s(12), capH = s(20);
                int capX = bx + bw - capW - s(14), capY = by + (bh - capH) / 2;
                VantaUiTheme.fillSquircle(g, capX, capY, capW, capH, s(7), VantaText.withAlpha(VantaUiTheme.surface(0xFFFFFFFF), 0.22f * a));
                VantaText.drawCentered(g, "Esc", capX + capW / 2.0f, capY + capH / 2.0f, s(11),
                        VantaText.withAlpha(VantaUiTheme.surface(0xFFFFFFFF), a), Weight.MEDIUM);
            } else {
                boolean danger = entry.kind == Kind.DANGER;
                int rest = danger ? VantaUiTheme.surface(0x16EF5D6B) : VantaUiTheme.surface(0x12FFFFFF);
                int lit = danger ? VantaUiTheme.surface(0x36EF5D6B) : VantaUiTheme.surface(0x26FFFFFF);
                int fill = VantaText.mix(rest, lit, entry.hover);
                VantaUiTheme.fillSquircle(g, bx, by, bw, bh, s(12), VantaText.withAlpha(fill, a));
                VantaUiTheme.outlineSquircle(g, bx, by, bw, bh, s(12),
                        VantaText.withAlpha(danger ? VantaUiTheme.surface(0xFFEF5D6B) : VantaUiTheme.surface(0xFFFFFFFF), (0.07f + 0.10f * entry.hover) * a));
                int text = danger ? VantaText.mix(VantaUiTheme.surface(0xFFE6A3AA), VantaUiTheme.surface(0xFFFF9AA4), entry.hover)
                        : VantaText.mix(VantaUiTheme.surface(0xFFD0CEC8), VantaUiTheme.surface(0xFFFFFFFF), entry.hover);
                if (!b.active) text = VantaText.withAlpha(text, 0.4f);
                int icon = s(16);
                int ix = bx + s(14);
                MenuIcons.draw(g, danger ? MenuIcons.Icon.ARROW_LEFT : entry.icon, ix, by + (bh - icon) / 2, icon,
                        VantaText.withAlpha(danger ? text : VantaText.mix(VantaUiTheme.surface(0xFF8E9BB1), accent, entry.hover), a));
                int tx = ix + icon + s(10);
                VantaText.draw(g, VantaText.fit(entry.label, s(14), Weight.MEDIUM, bx + bw - tx - s(10)), tx,
                        by + bh / 2.0f, s(14), VantaText.withAlpha(text, a), Weight.MEDIUM);
            }
            if (b.isFocused()) {
                VantaUiTheme.outlineSquircle(g, bx - 1, by - 1, bw + 2, bh + 2, s(13),
                        VantaText.withAlpha(VantaUiTheme.surface(0xFFFFFFFF), 0.85f * a), 1);
            }
        }
    }
}
