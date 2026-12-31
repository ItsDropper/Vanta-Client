package name.vantaclient.client.gui;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.CustomSkyFeature;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.render.CustomSky;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Picks the PNG that becomes the sky. Pictures can be dropped straight onto the window. */
public final class SkyScreen extends VantaToolScreen {
    private static final int COLUMNS = 2;
    private static final int ROWS = 2;
    private static final int CARD_W = 282;
    private static final int CARD_H = 186;
    private static final int GRID_X = 18;
    private static final int GRID_Y = 118;
    private static final int SIDE_X = 618;
    private static final int SIDE_W = 264;

    private final Map<String, CompletableFuture<CustomSky.Preview>> previews = new HashMap<>();
    private List<String> files = List.of();
    private String note = "";
    private int firstRow;

    public SkyScreen(Screen parent) {
        super(parent, "Custom sky");
        files = CustomSky.files();
    }

    private int lastRow() {
        return Math.max(0, (files.size() + COLUMNS - 1) / COLUMNS - ROWS);
    }

    @Override
    protected void drawWindow(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        title(g, "Custom sky", "Drop a PNG onto this window, then click it. Panorama, OptiFine 3 by 2 and cross layouts work.",
                mouseX, mouseY);
        button(g, GRID_X, 68, 150, 36, "Open sky folder", false, mouseX, mouseY,
                () -> net.minecraft.util.Util.getPlatform().openPath(CustomSky.folder()));
        button(g, GRID_X + 160, 68, 100, 36, "Refresh", false, mouseX, mouseY, this::refresh);
        if (!note.isEmpty()) {
            MenuTheme.text(g, font, MenuTheme.fit(font, note, 300, MenuTheme.FONT_SMALL), GRID_X + 276, 86,
                    MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }

        firstRow = Math.max(0, Math.min(firstRow, lastRow()));
        if (files.isEmpty()) {
            MenuTheme.text(g, font, "No pictures yet.", GRID_X, 160, MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
            MenuTheme.text(g, font, "Drop a .png here or put one in the sky folder.", GRID_X, 184,
                    MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }
        for (int slot = 0; slot < COLUMNS * ROWS; slot++) {
            int index = firstRow * COLUMNS + slot;
            if (index >= files.size()) break;
            card(g, files.get(index), GRID_X + slot % COLUMNS * (CARD_W + 8), GRID_Y + slot / COLUMNS * (CARD_H + 10),
                    mouseX, mouseY);
        }
        if (files.size() > COLUMNS * ROWS) {
            MenuTheme.text(g, font, files.size() + " pictures. Scroll for more.", GRID_X, HEIGHT - 30,
                    MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }
        side(g, config, mouseX, mouseY);
    }

    private void card(GuiGraphicsExtractor g, String name, int x, int y, int mouseX, int mouseY) {
        boolean chosen = name.equals(DropperUtilsConfig.get().skyFile);
        boolean hover = mouseX >= x && mouseY >= y && mouseX < x + CARD_W && mouseY < y + CARD_H;
        MenuTheme.fill(g, x, y, CARD_W, CARD_H, 12, MenuTheme.alpha(MenuTheme.wash(), hover ? 30 : 16));
        if (chosen) MenuTheme.outline(g, x, y, CARD_W, CARD_H, 12, MenuTheme.accent());

        CustomSky.Preview preview = previews.computeIfAbsent(name, CustomSky::preview).getNow(null);
        String detail;
        if (preview == null) {
            detail = "Reading…";
        } else if (preview.png().length == 0) {
            detail = "Could not be read";
        } else {
            Vg.imagePng(g, "sky/" + name + "/" + preview.png().length, preview.png(), x + 9, y + 9,
                    CARD_W - 18, (CARD_W - 18) / 2);
            detail = preview.layout().label() + ", " + preview.width() + " × " + preview.height();
        }
        if (chosen && CustomSky.status() == CustomSky.Status.LOADING) detail = "Loading…";
        if (chosen && CustomSky.status() == CustomSky.Status.FAILED) detail = CustomSky.problem();
        MenuTheme.text(g, font, MenuTheme.fit(font, name, CARD_W - 20, MenuTheme.FONT_UI), x + 10, y + CARD_H - 27,
                MenuTheme.ink(), MenuTheme.FONT_UI);
        MenuTheme.text(g, font, MenuTheme.fit(font, detail, CARD_W - 20, MenuTheme.FONT_SMALL), x + 10,
                y + CARD_H - 11, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        clickable(x, y, CARD_W, CARD_H, () -> choose(name));
    }

    private void side(GuiGraphicsExtractor g, DropperUtilsConfig config, int mouseX, int mouseY) {
        MenuTheme.fill(g, SIDE_X - 8, 68, SIDE_W + 16, HEIGHT - 86, 14, MenuTheme.alpha(MenuTheme.wash(), 14));
        boolean on = CustomSkyFeature.INSTANCE.isEnabled();
        button(g, SIDE_X, 78, SIDE_W, 34, on ? "Custom sky is on" : "Turn on Custom Sky", !on, mouseX, mouseY, () -> {
            CustomSkyFeature.INSTANCE.toggle();
            CustomSkyFeature.INSTANCE.saveConfig();
            commit();
            CustomSky.tick();
        });
        slider(g, SIDE_X, 126, SIDE_W, "Opacity", config.skyOpacity, 0, 100, "%", v -> config.skyOpacity = v);
        slider(g, SIDE_X, 180, SIDE_W, "Horizon fade", config.skyHorizon, 0, 100, "%", v -> config.skyHorizon = v);
        slider(g, SIDE_X, 234, SIDE_W, "Turn", config.skyTurn, 0, 359, "°", v -> config.skyTurn = v);
        slider(g, SIDE_X, 288, SIDE_W, "Spin per minute", config.skySpin, 0, 90, "°", v -> config.skySpin = v);
        toggle(g, SIDE_X, 348, SIDE_W, "Add onto the game sky", config.skyAdditive, () -> {
            config.skyAdditive = !config.skyAdditive;
            commit();
        });
        toggle(g, SIDE_X, 384, SIDE_W, "Keep sun, moon and stars", config.skyShowSun, () -> {
            config.skyShowSun = !config.skyShowSun;
            commit();
        });
        MenuTheme.text(g, font, "Adding suits stars painted on black.", SIDE_X, 430,
                MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        MenuTheme.text(g, font, "Overworld only. Shader packs draw their own sky.", SIDE_X, 450,
                MenuTheme.textDim(), MenuTheme.FONT_SMALL);
    }

    private void choose(String name) {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        config.skyFile = name;
        if (!CustomSkyFeature.INSTANCE.isEnabled()) {
            CustomSkyFeature.INSTANCE.toggle();
            CustomSkyFeature.INSTANCE.saveConfig();
        }
        commit();
        CustomSky.tick();
    }

    private void refresh() {
        previews.clear();
        files = CustomSky.files();
        note = "";
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        Path folder = CustomSky.folder();
        String added = null;
        int skipped = 0;
        for (Path path : paths) {
            String name = path.getFileName().toString();
            if (!name.toLowerCase(Locale.ROOT).endsWith(".png") || !Files.isRegularFile(path)) {
                skipped++;
                continue;
            }
            try {
                Files.copy(path, folder.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                added = name;
            } catch (IOException failure) {
                skipped++;
            }
        }
        refresh();
        if (skipped > 0) note = "Only .png pictures can be added.";
        if (added != null) choose(added);
    }

    @Override
    protected void commit() {
        DropperUtilsConfig.save();
    }

    @Override
    protected boolean scroll(int mouseX, int mouseY, double amount) {
        firstRow = Math.max(0, Math.min(lastRow(), firstRow - (int) Math.signum(amount)));
        return true;
    }
}
