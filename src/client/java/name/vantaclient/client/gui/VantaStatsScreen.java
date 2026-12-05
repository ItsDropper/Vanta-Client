package name.vantaclient.client.gui;

import name.vantaclient.client.gui.VantaText.Weight;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.framework.VantaUiTheme;
import name.vantaclient.client.gui.lobby.VantaLobbyBackdrop;
import name.vantaclient.client.gui.lobby.VantaLobbyScene;
import name.vantaclient.client.gui.menu.MenuIcons;
import name.vantaclient.client.gui.nvg.Vg;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Vanta's statistics page: tiles for the headline numbers and a bar chart of the most mined blocks. */
public final class VantaStatsScreen extends Screen implements VantaCompose.Screen, VantaLobbyBackdrop {
    private static final int TINT = 0xFF5BE0A0;

    private record Tile(String label, Identifier stat, Kind kind) {}

    private enum Kind { COUNT, TIME, DISTANCE }

    private static final List<Tile> TILES = List.of(
            new Tile("Play time", Stats.PLAY_TIME, Kind.TIME),
            new Tile("Deaths", Stats.DEATHS, Kind.COUNT),
            new Tile("Mob kills", Stats.MOB_KILLS, Kind.COUNT),
            new Tile("Jumps", Stats.JUMP, Kind.COUNT),
            new Tile("Walked", Stats.WALK_ONE_CM, Kind.DISTANCE),
            new Tile("Sprinted", Stats.SPRINT_ONE_CM, Kind.DISTANCE),
            new Tile("Flown", Stats.FLY_ONE_CM, Kind.DISTANCE),
            new Tile("Swum", Stats.SWIM_ONE_CM, Kind.DISTANCE),
            new Tile("Damage dealt", Stats.DAMAGE_DEALT, Kind.COUNT),
            new Tile("Damage taken", Stats.DAMAGE_TAKEN, Kind.COUNT),
            new Tile("Fish caught", Stats.FISH_CAUGHT, Kind.COUNT),
            new Tile("Animals bred", Stats.ANIMALS_BRED, Kind.COUNT));

    private final Screen parent;
    private final long[] values = new long[TILES.size()];
    private final List<String> minedNames = new ArrayList<>();
    private final List<Long> minedCounts = new ArrayList<>();
    private boolean waiting;
    private float intro;
    private long lastNanos;

    public VantaStatsScreen(Screen parent) {
        super(Component.literal("Statistics"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (minecraft.getConnection() != null) {
            waiting = true;
            minecraft.getConnection().send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_STATS));
        }
        refresh();
    }

    @Override
    public void tick() {
        super.tick();
        // The server's reply lands in the player's stats on its own; pick it up.
        if (++ticks % 10 == 0) {
            refresh();
            if (ticks >= 40) waiting = false;
        }
    }

    private int ticks;

    private void refresh() {
        if (minecraft == null || minecraft.player == null) return;
        var stats = minecraft.player.getStats();
        for (int i = 0; i < TILES.size(); i++) {
            values[i] = stats.getValue(Stats.CUSTOM.get(TILES.get(i).stat()));
        }
        List<Object[]> mined = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            int count = stats.getValue(Stats.BLOCK_MINED.get(block));
            if (count > 0) mined.add(new Object[]{block.getName().getString(), (long) count});
        }
        mined.sort(Comparator.comparingLong((Object[] e) -> (Long) e[1]).reversed());
        minedNames.clear();
        minedCounts.clear();
        for (int i = 0; i < Math.min(6, mined.size()); i++) {
            minedNames.add((String) mined.get(i)[0]);
            minedCounts.add((Long) mined.get(i)[1]);
        }
    }

    private static String format(long value, Kind kind) {
        switch (kind) {
            case TIME: {
                long seconds = value / 20;
                long hours = seconds / 3600;
                long minutes = (seconds % 3600) / 60;
                return hours > 0 ? hours + "h " + minutes + "m" : minutes + "m " + (seconds % 60) + "s";
            }
            case DISTANCE: {
                double meters = value / 100.0;
                return meters >= 1000 ? String.format(Locale.ROOT, "%.1f km", meters / 1000.0)
                        : String.format(Locale.ROOT, "%.0f m", meters);
            }
            default:
                return value >= 10_000 ? String.format(Locale.ROOT, "%.1fk", value / 1000.0) : Long.toString(value);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1_000_000_000.0f);
        lastNanos = now;
        intro += (1.0f - intro) * (1.0f - (float) Math.exp(-dt * 8.0f));
        VantaLobbyScene.update(mouseX, mouseY, width, height);
        float a = intro;
        Vg.enter();
        try {
            VantaWidgetStyle.renderBackdrop(g, width, height);
            int cw = Math.min(width - 16, 760);
            int cx = (width - cw) / 2;
            int cy = 12 + Math.round((1.0f - a) * 10);
            int ch = height - 24;
            VantaUiTheme.fillSquircle(g, cx, cy, cw, ch, 22, VantaText.withAlpha(0xFF0A1018, 0.90f * a));
            VantaUiTheme.outlineSquircle(g, cx, cy, cw, ch, 22, VantaText.withAlpha(0xFFFFFFFF, 0.10f * a));
            VantaUiTheme.fillSquircle(g, cx + 22, cy, cw - 44, 2, 1, VantaText.withAlpha(TINT, 0.9f * a));
            VantaUiTheme.fillSquircle(g, cx + 18, cy + 12, 34, 34, 11, VantaText.withAlpha(TINT, 0.20f * a));
            MenuIcons.draw(g, MenuIcons.Icon.GAUGE, cx + 26, cy + 20, 18, VantaText.withAlpha(TINT, a));
            VantaText.draw(g, "Statistics", cx + 64, cy + 22, 20, VantaText.withAlpha(0xFFFFFFFF, a), Weight.BOLD);
            String sub = minecraft.player == null ? "Join a world to see your numbers"
                    : waiting ? "Loading from the server" : "Everything you have done in this world";
            VantaText.draw(g, sub, cx + 64, cy + 40, 11, VantaText.withAlpha(0xFF8E9BB1, a), Weight.REGULAR);

            int cols = cw >= 560 ? 4 : cw >= 380 ? 3 : 2;
            int gap = 8;
            int tileW = (cw - 36 - gap * (cols - 1)) / cols;
            int tileH = 46;
            int top = cy + 62;
            for (int i = 0; i < TILES.size(); i++) {
                int tx = cx + 18 + (i % cols) * (tileW + gap);
                int ty = top + (i / cols) * (tileH + gap);
                if (ty + tileH > cy + ch - 120 && !minedNames.isEmpty()) continue;
                if (ty + tileH > cy + ch - 50) continue;
                VantaUiTheme.fillSquircle(g, tx, ty, tileW, tileH, 12, VantaText.withAlpha(0xFF141B27, 0.8f * a));
                VantaUiTheme.outlineSquircle(g, tx, ty, tileW, tileH, 12, VantaText.withAlpha(0xFFFFFFFF, 0.08f * a));
                VantaText.draw(g, TILES.get(i).label(), tx + 10, ty + 14, 10, VantaText.withAlpha(0xFF8E9BB1, a), Weight.REGULAR);
                VantaText.draw(g, format(values[i], TILES.get(i).kind()), tx + 10, ty + 31, 16, VantaText.withAlpha(0xFFFFFFFF, a), Weight.BOLD);
            }
            if (!minedNames.isEmpty()) {
                int rows = (TILES.size() + cols - 1) / cols;
                int chartY = Math.min(top + rows * (tileH + gap) + 4, cy + ch - 118);
                VantaText.draw(g, "Most mined", cx + 18, chartY + 8, 12, VantaText.withAlpha(TINT, a), Weight.BOLD);
                long max = minedCounts.get(0);
                int barW = cw - 36 - 130;
                for (int i = 0; i < minedNames.size(); i++) {
                    int ry = chartY + 20 + i * 14;
                    if (ry + 12 > cy + ch - 50) break;
                    VantaText.draw(g, VantaText.fit(minedNames.get(i), 10, Weight.REGULAR, 110), cx + 18, ry + 6, 10,
                            VantaText.withAlpha(0xFFA3AFC3, a), Weight.REGULAR);
                    int fill = Math.max(6, (int) Math.round(barW * (minedCounts.get(i) / (double) max)));
                    VantaUiTheme.fillSquircle(g, cx + 130, ry + 1, fill, 10, 5, VantaText.withAlpha(TINT, 0.8f * a));
                    VantaText.draw(g, Long.toString(minedCounts.get(i)), cx + 136 + fill, ry + 6, 10,
                            VantaText.withAlpha(0xFFFFFFFF, a), Weight.MEDIUM);
                }
            }
            boolean over = mouseX >= width / 2 - 60 && mouseX < width / 2 + 60 && mouseY >= height - 38 && mouseY < height - 14;
            doneHover += ((over ? 1.0f : 0.0f) - doneHover) * 0.25f;
            VantaUiTheme.fillSquircle(g, width / 2 - 60, height - 38, 120, 26, 13,
                    VantaText.withAlpha(VantaText.mix(TINT, 0xFFFFFFFF, 0.15f * doneHover), 0.9f * a));
            VantaText.drawCentered(g, "Done", width / 2.0f, height - 25, 13, VantaText.withAlpha(0xFF07101A, a), Weight.BOLD);
        } finally {
            Vg.exit();
        }
    }

    private float doneHover;

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && event.x() >= width / 2.0 - 60 && event.x() < width / 2.0 + 60
                && event.y() >= height - 38 && event.y() < height - 12) {
            onClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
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
