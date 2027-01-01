package name.vantaclient.client.gui;

import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Base for the full-window pickers: one fixed layout of {@value #WIDTH} by {@value #HEIGHT} units,
 * scaled to fit the game window. Subclasses draw each frame and register what can be clicked as they
 * draw it, so what is shown and what reacts to the mouse cannot drift apart.
 */
abstract class VantaToolScreen extends Screen implements VantaCompose.Screen {
    protected static final int WIDTH = 900;
    protected static final int HEIGHT = 580;
    private static final int KEY_BACKSPACE = 259;

    private record Zone(int x, int y, int w, int h, Runnable click, IntConsumer drag) {
        boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }
    }

    private final List<Zone> zones = new ArrayList<>();
    private final Screen parent;
    private Zone dragging;
    private float scale = 1.0f;
    private float left;
    private float top;

    protected VantaToolScreen(Screen parent, String title) {
        super(Component.literal(title));
        this.parent = parent;
    }

    /** Draws the shapes and text of the window, in layout units. */
    protected abstract void drawWindow(GuiGraphicsExtractor g, int mouseX, int mouseY);

    /** Draws what Minecraft has to render itself, such as item icons. */
    protected void drawGameLayer(GuiGraphicsExtractor g) {
    }

    /** Called when the value changed by dragging should be written to disk. */
    protected void commit() {
    }

    /** Text typed into the screen; returns false when the screen has no text field. */
    protected boolean type(String typed, boolean erase) {
        return false;
    }

    protected boolean scroll(int mouseX, int mouseY, double amount) {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        VantaFonts.warmStep(g, font, (float) minecraft.getWindow().getGuiScale());
        VantaCompose.renderScrim(g, width, height);
        scale = Math.min(width * 0.94f / WIDTH, height * 0.92f / HEIGHT);
        left = (width - WIDTH * scale) / 2.0f;
        top = (height - HEIGHT * scale) / 2.0f;
        int x = (int) toLayoutX(mouseX);
        int y = (int) toLayoutY(mouseY);
        zones.clear();
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        try {
            Vg.enter();
            try {
                MenuTheme.window(g, 0, 0, WIDTH, HEIGHT, 16, x, y);
                drawWindow(g, x, y);
            } finally {
                Vg.exit();
            }
            drawGameLayer(g);
        } finally {
            g.pose().popMatrix();
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    // ---- controls -----------------------------------------------------------------------------

    protected void clickable(int x, int y, int w, int h, Runnable action) {
        zones.add(new Zone(x, y, w, h, action, null));
    }

    protected void title(GuiGraphicsExtractor g, String heading, String hint, int mouseX, int mouseY) {
        button(g, 18, 18, 76, 34, "Back", false, mouseX, mouseY, this::onClose);
        MenuTheme.text(g, font, heading, 110, 27, MenuTheme.ink(), MenuTheme.FONT_HEADING);
        MenuTheme.text(g, font, hint, 110, 46, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
    }

    protected void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean strong,
                          int mouseX, int mouseY, Runnable action) {
        boolean hover = mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
        int accent = MenuTheme.accent();
        MenuTheme.fill(g, x, y, w, h, 10, strong ? MenuTheme.alpha(accent, hover ? 235 : 190)
                : MenuTheme.alpha(MenuTheme.wash(), hover ? 44 : 22));
        String text = MenuTheme.fit(font, label, w - 12, MenuTheme.FONT_MEDIUM);
        MenuTheme.text(g, font, text, x + (w - MenuTheme.width(font, text, MenuTheme.FONT_MEDIUM)) / 2,
                y + h / 2, strong ? 0xFFFFFFFF : MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
        clickable(x, y, w, h, action);
    }

    /** A labelled slider {@code w} wide and 42 tall. */
    protected void slider(GuiGraphicsExtractor g, int x, int y, int w, String label, int value, int min, int max,
                          String unit, IntConsumer setter) {
        MenuTheme.text(g, font, label, x, y + 8, MenuTheme.ink(), MenuTheme.FONT_UI);
        String shown = value + unit;
        MenuTheme.text(g, font, shown, x + w - MenuTheme.width(font, shown, MenuTheme.FONT_UI), y + 8,
                MenuTheme.textDim(), MenuTheme.FONT_UI);
        int track = y + 26;
        int filled = Math.round(w * (Math.max(min, Math.min(max, value)) - min) / (float) (max - min));
        MenuTheme.fill(g, x, track, w, 6, 3, MenuTheme.alpha(MenuTheme.wash(), 40));
        MenuTheme.fill(g, x, track, Math.max(6, filled), 6, 3, MenuTheme.accent());
        MenuTheme.fill(g, x + Math.max(0, Math.min(w - 14, filled - 7)), track - 4, 14, 14, 7, 0xFFFFFFFF);
        zones.add(new Zone(x, y + 16, w, 26, null, mouse -> {
            float share = Math.max(0.0f, Math.min(1.0f, (mouse - x) / (float) w));
            setter.accept(min + Math.round(share * (max - min)));
        }));
    }

    protected void toggle(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean on, Runnable flip) {
        MenuTheme.text(g, font, label, x, y + 12, MenuTheme.ink(), MenuTheme.FONT_UI);
        int tx = x + w - 42;
        MenuTheme.fill(g, tx, y + 1, 42, 22, 11, on ? MenuTheme.accent() : MenuTheme.alpha(MenuTheme.wash(), 45));
        MenuTheme.fill(g, tx + (on ? 22 : 3), y + 4, 16, 16, 8, 0xFFFFFFFF);
        clickable(x, y, w, 24, flip);
    }

    // ---- input --------------------------------------------------------------------------------

    private double toLayoutX(double x) {
        return (x - left) / scale;
    }

    private double toLayoutY(double y) {
        return (y - top) / scale;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double x = toLayoutX(event.x());
            double y = toLayoutY(event.y());
            // The last thing drawn is on top, so it gets the click.
            for (int i = zones.size() - 1; i >= 0; i--) {
                Zone zone = zones.get(i);
                if (!zone.contains(x, y)) continue;
                if (zone.drag() != null) {
                    dragging = zone;
                    zone.drag().accept((int) x);
                } else {
                    zone.click().run();
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging == null) return super.mouseDragged(event, dragX, dragY);
        dragging.drag().accept((int) toLayoutX(event.x()));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging == null) return super.mouseReleased(event);
        dragging = null;
        commit();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return scroll((int) toLayoutX(mouseX), (int) toLayoutY(mouseY), scrollY)
                || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == KEY_BACKSPACE && type("", true)) return true;
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        int code = event.codepoint();
        if (code >= 32 && code != 127 && type(new String(Character.toChars(code)), false)) return true;
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        commit();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
