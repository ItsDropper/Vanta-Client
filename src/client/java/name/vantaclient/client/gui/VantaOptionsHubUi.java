package name.vantaclient.client.gui;

import name.vantaclient.client.gui.VantaText.Weight;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import name.vantaclient.client.gui.menu.MenuIcons;
import name.vantaclient.client.gui.nvg.Vg;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.ArrayList;
import java.util.List;

/**
 * The Options hub as a grid of category tiles. The vanilla buttons stay the real controls; this
 * class places them in tiles and paints each with an icon badge in its own tint.
 */
public final class VantaOptionsHubUi implements Renderable {
    private record Look(MenuIcons.Icon icon, int tint, String hint) {}

    private static final class Tile {
        final AbstractButton button;
        final String label;
        final Look look;
        final boolean done;
        float hover;

        Tile(AbstractButton button, String label, Look look, boolean done) {
            this.button = button;
            this.label = label;
            this.look = look;
            this.done = done;
        }
    }

    private final Screen screen;
    private final List<Tile> tiles = new ArrayList<>();
    private final List<AbstractWidget> controls = new ArrayList<>();
    private int cardX, cardY, cardW, cardH, pad, titleY;
    private int placedX, placedY, placedW;
    private int lastW = -1, lastH = -1;
    private float scale = 1.0f;
    private long lastNanos = System.nanoTime();
    private float intro;

    private VantaOptionsHubUi(Screen screen, List<AbstractWidget> widgets) {
        this.screen = screen;
        for (AbstractWidget widget : widgets) {
            if (widget instanceof AbstractButton button) {
                String key = keyOf(button.getMessage());
                boolean done = key.equals("gui.done");
                String label = button.getMessage().getString();
                if (label.endsWith("...")) label = label.substring(0, label.length() - 3);
                tiles.add(new Tile(button, label, lookFor(key), done));
                button.setMessage(Component.empty());
                VantaPauseUi.own(button);
            } else {
                controls.add(widget);
                VantaPauseUi.own(widget); // painted below in NanoVG, which draws over vanilla widgets
            }
        }
        layout();
    }

    public static VantaOptionsHubUi create(Screen screen, List<AbstractWidget> widgets) {
        return new VantaOptionsHubUi(screen, widgets);
    }

    private static String keyOf(Component message) {
        return message.getContents() instanceof TranslatableContents translatable ? translatable.getKey() : "";
    }

    private static Look lookFor(String key) {
        if (key.contains("skinCustomisation")) return new Look(MenuIcons.Icon.PROFILES, 0xFFB38CFF, "Skin layers and hand");
        if (key.contains("sounds")) return new Look(MenuIcons.Icon.BELL, 0xFF7C9CFF, "Volume mix");
        if (key.contains("video")) return new Look(MenuIcons.Icon.GAUGE, 0xFF39C6F4, "Graphics and performance");
        if (key.contains("controls")) return new Look(MenuIcons.Icon.KEYBINDS, 0xFFFFA64D, "Keys and mouse");
        if (key.contains("language")) return new Look(MenuIcons.Icon.GRID, 0xFF5EE0B0, "Language and region");
        if (key.contains("chat")) return new Look(MenuIcons.Icon.CHAT, 0xFF6BDC8B, "Chat display and filters");
        if (key.contains("resourcepack")) return new Look(MenuIcons.Icon.FOLDER, 0xFFF2C14E, "Resource packs");
        if (key.contains("accessibility")) return new Look(MenuIcons.Icon.INFO, 0xFF4CD7D0, "Readability and motion");
        if (key.contains("telemetry")) return new Look(MenuIcons.Icon.SEARCH, 0xFF9AA7BD, "Data sharing");
        if (key.contains("credits")) return new Look(MenuIcons.Icon.STAR, 0xFFE58AB4, "Credits and attribution");
        if (key.contains("online")) return new Look(MenuIcons.Icon.SPARKLE, 0xFF8AD0FF, "Realms and online");
        if (key.contains("difficulty") || key.contains("lock")) return new Look(MenuIcons.Icon.SLIDERS, 0xFFFF8E8E, "World rules");
        return new Look(MenuIcons.Icon.WRENCH, 0xFF8AA4C8, "");
    }

    private int s(float value) {
        return Math.round(value * scale);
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
        List<Tile> grid = new ArrayList<>();
        Tile done = null;
        for (Tile tile : tiles) {
            if (tile.done) done = tile; else grid.add(tile);
        }
        int rows = (grid.size() + 1) / 2;
        int designH = 22 + 62 + controls.size() * 42 + rows * 64 + (done != null ? 56 : 0) + 22;
        scale = Math.max(0.1f, Math.min(1.0f, Math.min(screen.width / 620.0f, (screen.height - 24.0f) / designH)));
        pad = s(22);
        cardW = Math.min(s(560), Math.max(s(120), screen.width - s(16)));
        cardH = s(designH);
        cardX = (screen.width - cardW) / 2;
        cardY = Math.max(s(8), (screen.height - cardH) / 2);
        int colW = cardW - pad * 2;
        int x = cardX + pad;
        int y = cardY + pad;
        titleY = y;
        y += s(62);
        for (AbstractWidget control : controls) {
            control.setX(x);
            control.setY(y);
            control.setWidth(colW);
            control.setHeight(s(32));
            y += s(42);
        }
        int gap = s(10);
        int halfW = (colW - gap) / 2;
        for (int i = 0; i < grid.size(); i++) {
            AbstractButton button = grid.get(i).button;
            boolean lonely = i == grid.size() - 1 && grid.size() % 2 == 1;
            button.setX(x + (lonely ? 0 : (i % 2) * (halfW + gap)));
            button.setY(y);
            button.setWidth(lonely ? colW : halfW);
            button.setHeight(s(54));
            if (lonely || i % 2 == 1) y += s(64);
        }
        if (done != null) {
            done.button.setX(x);
            done.button.setY(y + s(2));
            done.button.setWidth(colW);
            done.button.setHeight(s(44));
        }
        if (!tiles.isEmpty()) {
            placedX = tiles.get(0).button.getX();
            placedY = tiles.get(0).button.getY();
            placedW = tiles.get(0).button.getWidth();
        }
        lastW = screen.width;
        lastH = screen.height;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        lightX = mouseX;
        lightY = mouseY;
        Vg.enter();
        try {
            render0(g);
        } finally {
            Vg.exit();
        }
    }

    private int lightX = -10_000, lightY = -10_000;

    private void render0(GuiGraphicsExtractor g) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000.0f);
        lastNanos = now;
        float blend = 1.0f - (float) Math.exp(-dt * 16.0f);
        intro += (1.0f - intro) * (1.0f - (float) Math.exp(-dt * 10.0f));
        // Vanilla re-runs repositionElements() when this screen is shown again (coming back from a
        // subscreen), which puts the buttons back in its own grid; lay them out again when that happens.
        boolean displaced = !tiles.isEmpty() && (tiles.get(0).button.getX() != placedX
                || tiles.get(0).button.getY() != placedY || tiles.get(0).button.getWidth() != placedW);
        if (lastW != screen.width || lastH != screen.height || displaced) layout();
        VantaUiTheme theme = new VantaUiTheme();
        int accent = theme.accent();
        float a = intro;
        int slide = Math.round((1.0f - a) * s(12));

        int cy = cardY + slide;
        name.vantaclient.client.gui.menu.MenuTheme.halo(g, cardX, cy, cardW, cardH, s(24), accent);
        VantaUiTheme.fillSquircle(g, cardX, cy, cardW, cardH, s(24), VantaText.withAlpha(0xFF0F1012, 0.90f * a));
        VantaUiTheme.outlineSquircle(g, cardX, cy, cardW, cardH, s(24), VantaText.withAlpha(0xFFFFFFFF, 0.10f * a));
        name.vantaclient.client.gui.menu.MenuTheme.shine(g, cardX, cy, cardW, cardH, s(24), accent, lightX, lightY);

        int x = cardX + pad;
        VantaText.draw(g, "Options", x, titleY + s(18) + slide, s(24), VantaText.withAlpha(0xFFFFFFFF, a), Weight.BOLD);
        VantaText.draw(g, "Minecraft and Vanta settings", x, titleY + s(44) + slide, s(12),
                VantaText.withAlpha(0xFFA3AFC3, a), Weight.REGULAR);

        for (AbstractWidget control : controls) {
            if (control instanceof net.minecraft.client.gui.components.AbstractSliderButton slider) {
                VantaWidgetStyle.renderSlider(g, slider, ((name.vantaclient.mixin.accessor.SliderAccessor) slider).vanta$value());
            }
        }
        for (Tile tile : tiles) {
            AbstractButton b = tile.button;
            float target = b.active && (b.isHovered() || b.isFocused()) ? 1.0f : 0.0f;
            tile.hover += (target - tile.hover) * blend;
            if (Math.abs(target - tile.hover) < 0.01f) tile.hover = target;
            int bx = b.getX(), by = b.getY() + slide, bw = b.getWidth(), bh = b.getHeight();
            if (tile.done) {
                int fill = VantaText.mix(accent, 0xFFFFFFFF, 0.16f * tile.hover);
                VantaUiTheme.fillSquircle(g, bx, by, bw, bh, s(14), VantaText.withAlpha(fill, a));
                VantaText.drawCentered(g, tile.label, bx + bw / 2.0f, by + bh / 2.0f, s(15),
                        VantaText.withAlpha(0xFFFFFFFF, a), Weight.BOLD);
            } else {
                int tint = tile.look.tint();
                VantaUiTheme.fillSquircle(g, bx, by, bw, bh, s(14),
                        VantaText.withAlpha(VantaText.mix(0xFF1A1B1D, tint, 0.10f * tile.hover), (0.78f + 0.12f * tile.hover) * a));
                VantaUiTheme.outlineSquircle(g, bx, by, bw, bh, s(14),
                        VantaText.withAlpha(VantaText.mix(0xFFFFFFFF, tint, tile.hover), (0.08f + 0.40f * tile.hover) * a));
                name.vantaclient.client.gui.menu.MenuTheme.cursorLight(g, bx, by, bw, bh, s(14), lightX, lightY, tint);
                int badge = s(34);
                int bxx = bx + s(10);
                int byy = by + (bh - badge) / 2;
                name.vantaclient.client.gui.nvg.Vg.glow(g, bxx, byy, badge, badge, s(10), s(22),
                        VantaText.withAlpha(tint, (0.25f + 0.5f * tile.hover) * a));
                VantaUiTheme.fillSquircle(g, bxx, byy, badge, badge, s(10), VantaText.withAlpha(tint, (0.16f + 0.14f * tile.hover) * a));
                int icon = s(18);
                MenuIcons.draw(g, tile.look.icon(), bxx + (badge - icon) / 2, byy + (badge - icon) / 2, icon,
                        VantaText.withAlpha(tint, a));
                int tx = bxx + badge + s(12);
                int room = bx + bw - tx - s(10);
                boolean hint = !tile.look.hint().isEmpty();
                VantaText.draw(g, VantaText.fit(tile.label, s(14), Weight.MEDIUM, room), tx,
                        by + bh / 2.0f - (hint ? s(8) : 0), s(14), VantaText.withAlpha(0xFFFFFFFF, a), Weight.MEDIUM);
                if (hint) {
                    VantaText.draw(g, VantaText.fit(tile.look.hint(), s(11), Weight.REGULAR, room), tx,
                            by + bh / 2.0f + s(9), s(11), VantaText.withAlpha(0xFF8E9BB1, a), Weight.REGULAR);
                }
            }
            if (b.isFocused()) {
                VantaUiTheme.outlineSquircle(g, bx - 1, by - 1, bw + 2, bh + 2, s(15),
                        VantaText.withAlpha(0xFFFFFFFF, 0.85f * a), 1);
            }
        }
    }
}
