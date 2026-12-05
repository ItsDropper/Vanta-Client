package name.vantaclient.client.gui;

import name.vantaclient.client.gui.menu.MenuTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Vanta's look for vanilla buttons on screens Vanta does not replace yet (options, world
 * creation, disconnect and so on). Fixed dark glass so the vanilla white label always reads.
 */
public final class VantaWidgetStyle {
    private static final Map<AbstractButton, Float> HOVER = new WeakHashMap<>();

    private VantaWidgetStyle() {}

    /** Backdrop for Vanta screens: the lobby shows through a soft NanoVG shade, or a plain scrim without it. */
    public static void renderBackdrop(GuiGraphics graphics, int width, int height) {
        if (!name.vantaclient.client.gui.lobby.VantaLobbyWorld.isActive()) {
            name.vantaclient.client.gui.compose.VantaCompose.renderScrim(graphics, width, height);
            return;
        }
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            MenuTheme.gradient(graphics, 0, 0, width, height, 0, 0x55060A12, 0x88060A12);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    public static void renderButton(GuiGraphics graphics, AbstractButton button) {
        int x = button.getX();
        int y = button.getY();
        int width = button.getWidth();
        int height = button.getHeight();
        if (width < 4 || height < 4) return;

        boolean active = button.isActive();
        float target = active && (button.isHovered() || button.isFocused()) ? 1.0f : 0.0f;
        float current = HOVER.getOrDefault(button, 0.0f);
        current += (target - current) * 0.28f;
        if (Math.abs(target - current) < 0.01f) current = target;
        HOVER.put(button, current);

        int radius = Math.min(10, height / 2);
        int base = active ? 0xCC121823 : 0x99121823;
        MenuTheme.fill(graphics, x, y, width, height, radius, base);
        if (current > 0.01f) {
            MenuTheme.fill(graphics, x, y, width, height, radius,
                    MenuTheme.alpha(0xFFFFFFFF, Math.round(26 * current)));
        }
        int accent = MenuTheme.accent();
        int border = button.isFocused()
                ? MenuTheme.alpha(accent, 220)
                : MenuTheme.alpha(mix(0x38FFFFFF, accent, current), Math.round(56 + 120 * current));
        MenuTheme.outline(graphics, x, y, width, height, radius, border);
    }

    private static int mix(int a, int b, float t) {
        return MenuTheme.mix(a | 0xFF000000, b | 0xFF000000, t);
    }
}
