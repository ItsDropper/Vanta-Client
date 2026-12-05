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

    /** Slider: glass pill, accent fill up to the value, a small handle and the vanilla label on top. */
    public static void renderSlider(GuiGraphics graphics, net.minecraft.client.gui.components.AbstractSliderButton slider,
                                    double value) {
        int x = slider.getX();
        int y = slider.getY();
        int width = slider.getWidth();
        int height = slider.getHeight();
        if (width < 8 || height < 4) return;
        boolean active = slider.isActive();
        boolean lit = active && (slider.isHovered() || slider.isFocused());
        int radius = Math.min(10, height / 2);
        MenuTheme.fill(graphics, x, y, width, height, radius, active ? 0xCC121823 : 0x99121823);
        float clamped = (float) Math.max(0.0, Math.min(1.0, value));
        int fillW = Math.max(radius * 2, Math.round(width * clamped));
        MenuTheme.fill(graphics, x, y, Math.min(width, fillW), height, radius,
                MenuTheme.alpha(MenuTheme.accent(), active ? (lit ? 120 : 84) : 40));
        int handleX = x + Math.round((width - 6) * clamped);
        MenuTheme.fill(graphics, handleX, y + 3, 6, height - 6, 3,
                MenuTheme.alpha(0xFFFFFFFF, active ? (lit ? 255 : 210) : 90));
        MenuTheme.outline(graphics, x, y, width, height, radius,
                slider.isFocused() ? MenuTheme.alpha(MenuTheme.accent(), 220)
                        : MenuTheme.alpha(0xFFFFFFFF, lit ? 90 : 40));
        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        String label = slider.getMessage().getString();
        graphics.drawCenteredString(client.font, label, x + width / 2, y + (height - 8) / 2,
                active ? 0xFFFFFFFF : 0xFF8A93A3);
    }

    /** Shade behind vanilla menus: the lobby (or world) shows through, darker toward the bottom. */
    public static void renderMenuShade(GuiGraphics graphics, int x, int y, int width, int height) {
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            MenuTheme.gradient(graphics, x, y, width, height, 0, 0x73060A12, 0xB0060A12);
        } finally {
            name.vantaclient.client.gui.nvg.Vg.exit();
        }
    }

    private record Header(String match, name.vantaclient.client.gui.menu.MenuIcons.Icon icon, int tint) {}

    private static final Header[] HEADERS = {
            new Header("VideoSettings", name.vantaclient.client.gui.menu.MenuIcons.Icon.GAUGE, 0xFF39C6F4),
            new Header("SoundOptions", name.vantaclient.client.gui.menu.MenuIcons.Icon.BELL, 0xFF7C9CFF),
            new Header("KeyBind", name.vantaclient.client.gui.menu.MenuIcons.Icon.KEYBINDS, 0xFFFFA64D),
            new Header("ControlsScreen", name.vantaclient.client.gui.menu.MenuIcons.Icon.KEYBINDS, 0xFFFFA64D),
            new Header("MouseSettings", name.vantaclient.client.gui.menu.MenuIcons.Icon.MOUSE, 0xFFFFA64D),
            new Header("ChatOptions", name.vantaclient.client.gui.menu.MenuIcons.Icon.CHAT, 0xFF6BDC8B),
            new Header("Accessibility", name.vantaclient.client.gui.menu.MenuIcons.Icon.INFO, 0xFF4CD7D0),
            new Header("SkinCustomization", name.vantaclient.client.gui.menu.MenuIcons.Icon.PROFILES, 0xFFB38CFF),
            new Header("Language", name.vantaclient.client.gui.menu.MenuIcons.Icon.GRID, 0xFF5EE0B0),
            new Header("OnlineOptions", name.vantaclient.client.gui.menu.MenuIcons.Icon.SPARKLE, 0xFF8AD0FF),
            new Header("Telemetry", name.vantaclient.client.gui.menu.MenuIcons.Icon.SEARCH, 0xFF9AA7BD),
            new Header("Credits", name.vantaclient.client.gui.menu.MenuIcons.Icon.STAR, 0xFFE58AB4),
            new Header("PackSelection", name.vantaclient.client.gui.menu.MenuIcons.Icon.FOLDER, 0xFFF2C14E),
            new Header("StatsScreen", name.vantaclient.client.gui.menu.MenuIcons.Icon.GAUGE, 0xFF5BE0A0),
            new Header("Advancements", name.vantaclient.client.gui.menu.MenuIcons.Icon.STAR_FILLED, 0xFFF2C14E),
            new Header("Report", name.vantaclient.client.gui.menu.MenuIcons.Icon.INFO, 0xFFFF7A86),
            new Header("ModsScreen", name.vantaclient.client.gui.menu.MenuIcons.Icon.MODS, 0xFF8FA8FF),
    };

    private static boolean hasOptionList(String className) {
        return className.contains("VideoSettings") || className.contains("SoundOptions")
                || className.contains("MouseSettings") || className.contains("ChatOptions")
                || className.contains("Accessibility") || className.contains("SkinCustomization")
                || className.contains("OnlineOptions");
    }

    /** A tinted glow and a large faint icon in the top corner, one per kind of screen. */
    public static void renderHeaderAccent(GuiGraphics graphics, net.minecraft.client.gui.screens.Screen screen) {
        String className = screen.getClass().getName();
        Header header = null;
        for (Header candidate : HEADERS) {
            if (className.contains(candidate.match())) {
                header = candidate;
                break;
            }
        }
        if (header == null) return;
        int width = screen.width;
        int glowH = Math.min(screen.height, 110);
        name.vantaclient.client.gui.nvg.Vg.enter();
        try {
            MenuTheme.gradient(graphics, 0, 0, width, glowH, 0, MenuTheme.alpha(header.tint(), 64), MenuTheme.alpha(header.tint(), 0));
            int size = Math.min(64, glowH - 8);
            name.vantaclient.client.gui.menu.MenuIcons.draw(graphics, header.icon(), 22, 12, size,
                    MenuTheme.alpha(header.tint(), 150));
            MenuTheme.fill(graphics, width / 2 - 20, 36, 40, 3, 1, MenuTheme.alpha(header.tint(), 220));
            if (hasOptionList(className) && screen.width >= 240 && screen.height >= 150) {
                // Glass card behind the option list, edged in the screen's own tint.
                int cardW = Math.min(screen.width - 16, 400);
                int cardX = (screen.width - cardW) / 2;
                int cardY = 40;
                int cardH = screen.height - 40 - 34;
                MenuTheme.fill(graphics, cardX, cardY, cardW, cardH, 14, 0x990A1018);
                MenuTheme.outline(graphics, cardX, cardY, cardW, cardH, 14, MenuTheme.alpha(header.tint(), 90));
                MenuTheme.fill(graphics, cardX + 14, cardY, cardW - 28, 2, 1, MenuTheme.alpha(header.tint(), 200));
            }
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
