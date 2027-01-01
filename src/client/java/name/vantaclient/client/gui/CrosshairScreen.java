package name.vantaclient.client.gui;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.util.CrosshairShape;
import name.vantaclient.client.util.Palette;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Pixel editor for the custom crosshair. */
public final class CrosshairScreen extends VantaToolScreen {
    private static final int CELL = 30;
    private static final int GRID_X = 24;
    private static final int GRID_Y = 84;
    private static final int SIDE_X = 520;
    private static final int SIDE_W = 356;

    public CrosshairScreen(Screen parent) {
        super(parent, "Crosshair editor");
    }

    @Override
    protected void drawWindow(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        title(g, "Crosshair editor", "Click pixels to turn them on and off", mouseX, mouseY);
        String pixels = CrosshairShape.sanitize(config.crosshairPixels);
        int color = Palette.rgb(config.crosshairColor);
        for (int index = 0; index < pixels.length(); index++) {
            int column = index % CrosshairShape.SIZE;
            int row = index / CrosshairShape.SIZE;
            int x = GRID_X + column * CELL;
            int y = GRID_Y + row * CELL;
            boolean centre = column == CrosshairShape.SIZE / 2 || row == CrosshairShape.SIZE / 2;
            MenuTheme.fill(g, x + 1, y + 1, CELL - 2, CELL - 2, 4, pixels.charAt(index) == '1'
                    ? color : MenuTheme.alpha(MenuTheme.wash(), centre ? 34 : 18));
            int target = index;
            clickable(x, y, CELL, CELL, () -> {
                config.crosshairPixels = CrosshairShape.flip(config.crosshairPixels, target);
                DropperUtilsConfig.save();
            });
        }

        int y = GRID_Y;
        for (int i = 0; i < CrosshairShape.PRESETS.size(); i++) {
            String preset = CrosshairShape.PRESETS.get(i);
            button(g, SIDE_X + (i % 4) * 90, y + (i / 4) * 40, 86, 34, preset,
                    pixels.equals(CrosshairShape.preset(preset)), mouseX, mouseY, () -> {
                        config.crosshairPixels = CrosshairShape.preset(preset);
                        DropperUtilsConfig.save();
                    });
        }
        y += 96;
        for (int i = 0; i < Palette.NAMES.size(); i++) {
            String name = Palette.NAMES.get(i);
            int sx = SIDE_X + (i % 6) * 60;
            int sy = y + (i / 6) * 44;
            if (name.equals(config.crosshairColor)) MenuTheme.fill(g, sx - 3, sy - 3, 40, 40, 20, MenuTheme.accent());
            MenuTheme.fill(g, sx, sy, 34, 34, 17, Palette.rgb(name));
            clickable(sx, sy, 34, 34, () -> {
                config.crosshairColor = name;
                DropperUtilsConfig.save();
            });
        }
        y += 100;
        slider(g, SIDE_X, y, SIDE_W, "Size", config.crosshairSize, 50, 300, "%", v -> config.crosshairSize = v);
        y += 56;
        toggle(g, SIDE_X, y, SIDE_W, "Dark outline", config.crosshairOutline, () -> {
            config.crosshairOutline = !config.crosshairOutline;
            DropperUtilsConfig.save();
        });
        y += 36;
        toggle(g, SIDE_X, y, SIDE_W, "Red on a target", config.crosshairTargetColor, () -> {
            config.crosshairTargetColor = !config.crosshairTargetColor;
            DropperUtilsConfig.save();
        });
    }

    @Override
    protected void commit() {
        DropperUtilsConfig.save();
    }
}
