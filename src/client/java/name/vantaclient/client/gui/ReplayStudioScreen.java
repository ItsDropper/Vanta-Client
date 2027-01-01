package name.vantaclient.client.gui;

import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.replay.CameraPath;
import name.vantaclient.client.replay.ReplayFiles;
import name.vantaclient.client.replay.ReplayHud;
import name.vantaclient.client.replay.ReplayPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The editing overlay: the world stays visible, with the timeline and camera tools along the bottom and
 * a top-down view of the players and the camera path in the corner. Closing it returns to free flight.
 */
public final class ReplayStudioScreen extends Screen implements VantaCompose.Screen {
    private static final int WIDTH = 900;
    private static final int PANEL = 150;
    private static final int TRACK_X = 74;
    private static final int TRACK_W = 752;
    private static final int MAP = 210;
    private static final double MAP_RANGE = 40;
    private static final int PANEL_COLOR = 0xE6100E18;
    private static final int INK = 0xFFF2F0FA;
    private static final int DIM = 0xFF9C98B0;

    private record Zone(float x, float y, float w, float h, Runnable click) {}

    private final List<Zone> zones = new ArrayList<>();
    private float scale = 1;
    private float panelTop;
    private float panelLeft;
    private int scrubbing = -1;

    public ReplayStudioScreen() {
        super(Component.literal("Replay Studio"));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // The replay is what is being edited, so nothing dims or blurs it.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        ReplayPlayer player = ReplayPlayer.get();
        if (!player.active()) {
            onClose();
            return;
        }
        scale = Math.min(width / (float) (WIDTH + 16), height / 520.0f);
        panelLeft = (width - WIDTH * scale) / 2;
        panelTop = height - (PANEL + 8) * scale;
        zones.clear();
        Vg.enter();
        try {
            int mx = (int) ((mouseX - panelLeft) / scale);
            int my = (int) ((mouseY - panelTop) / scale);
            g.pose().pushMatrix();
            g.pose().translate(panelLeft, panelTop);
            g.pose().scale(scale, scale);
            timeline(g, player, mx, my);
            g.pose().popMatrix();

            float mapLeft = width - (MAP + 8) * scale;
            float mapTop = 8 * scale;
            g.pose().pushMatrix();
            g.pose().translate(mapLeft, mapTop);
            g.pose().scale(scale, scale);
            map(g, player, mapLeft, mapTop);
            g.pose().popMatrix();
        } finally {
            Vg.exit();
        }
    }

    private void timeline(GuiGraphics g, ReplayPlayer player, int mx, int my) {
        MenuTheme.fill(g, 0, 0, WIDTH, PANEL, 16, PANEL_COLOR);
        int length = Math.max(1, player.length());
        int at = scrubbing >= 0 ? scrubbing : player.position();

        label(g, ReplayHud.time(at), 18, 28, INK);
        label(g, ReplayHud.time(length), TRACK_X + TRACK_W + 14, 28, DIM);
        MenuTheme.fill(g, TRACK_X, 24, TRACK_W, 8, 4, 0x30FFFFFF);
        if (player.loopFrom() >= 0) {
            int from = x(player.loopFrom(), length);
            int to = player.loopTo() < 0 ? from + 3 : x(player.loopTo(), length);
            MenuTheme.fill(g, from, 18, Math.max(3, to - from), 20, 4, MenuTheme.alpha(MenuTheme.accent(), 60));
        }
        MenuTheme.fill(g, TRACK_X, 24, Math.max(4, x(at, length) - TRACK_X), 8, 4, MenuTheme.accent());
        for (ReplayFiles.Marker marker : player.markers()) {
            int mxAt = x(marker.tick(), length);
            MenuTheme.fill(g, mxAt - 2, 14, 5, 9, 2, ReplayHud.markerColor(marker.kind()));
            if (my >= 12 && my < 36 && Math.abs(mx - mxAt) < 6) label(g, marker.label(), mxAt - 20, 7, INK);
        }
        // Camera keyframes on their own lane.
        label(g, "Camera", 18, 50, DIM);
        MenuTheme.fill(g, TRACK_X, 49, TRACK_W, 2, 1, 0x20FFFFFF);
        Integer last = null;
        for (int key : player.path().keys().keySet()) {
            if (last != null) {
                MenuTheme.fill(g, x(last, length), 49, Math.max(1, x(key, length) - x(last, length)), 2, 1,
                        MenuTheme.accent());
            }
            MenuTheme.fill(g, x(key, length) - 5, 45, 10, 10, 3, INK);
            last = key;
        }
        MenuTheme.fill(g, x(at, length) - 1, 14, 3, 42, 1, INK);
        MenuTheme.fill(g, x(at, length) - 7, 21, 14, 14, 7, INK);

        int x = 14;
        x = button(g, x, 68, 64, "-10 s", false, mx, my, () -> player.seek(player.position() - 200));
        x = button(g, x, 68, 52, "-1 f", false, mx, my, () -> step(player, -1));
        x = button(g, x, 68, 76, player.paused() ? "Play" : "Pause", true, mx, my,
                () -> player.setPaused(!player.paused()));
        x = button(g, x, 68, 52, "+1 f", false, mx, my, () -> step(player, 1));
        x = button(g, x, 68, 64, "+10 s", false, mx, my, () -> player.seek(player.position() + 200));
        x += 14;
        x = button(g, x, 68, 34, "-", false, mx, my, () -> player.changeSpeed(-1));
        label(g, speed(player.speed()), x + 4, 83, INK);
        x += 48;
        x = button(g, x, 68, 34, "+", false, mx, my, () -> player.changeSpeed(1));
        x += 14;
        x = button(g, x, 68, 88, "Prev mark", false, mx, my, () -> player.jumpToMarker(-1));
        x = button(g, x, 68, 88, "Next mark", false, mx, my, () -> player.jumpToMarker(1));
        button(g, x, 68, 96, player.loopFrom() < 0 ? "Loop from" : player.loopTo() < 0 ? "Loop to" : "Stop loop",
                player.loopFrom() >= 0, mx, my, player::cycleLoop);
        button(g, WIDTH - 78, 68, 64, "Exit", false, mx, my, player::exit);

        x = 14;
        x = button(g, x, 108, 96, "Add key", true, mx, my, player::addKey);
        x = button(g, x, 108, 96, "Remove key", false, mx, my, player::removeKey);
        x = button(g, x, 108, 96, "Play path", player.followingPath(), mx, my,
                () -> player.setFollowingPath(!player.followingPath()));
        x = button(g, x, 108, 80, player.path().smooth() ? "Smooth" : "Linear", false, mx, my, () -> {
            player.path().setSmooth(!player.path().smooth());
            player.savePath();
        });
        x += 14;
        String view = player.viewName();
        x = button(g, x, 108, 170, view == null ? "Free camera" : view, view != null, mx, my, player::nextView);
        x = button(g, x, 108, 110, switch (minecraft.options.getCameraType()) {
            case FIRST_PERSON -> "First person";
            case THIRD_PERSON_BACK -> "Behind";
            case THIRD_PERSON_FRONT -> "In front";
        }, false, mx, my, () -> minecraft.options.setCameraType(minecraft.options.getCameraType().cycle()));
        if (view != null) label(g, "Reconstructed view", x + 10, 123, DIM);
    }

    /** Players, camera keys and the path seen from above, centred on the camera. North is up. */
    private void map(GuiGraphics g, ReplayPlayer player, float left, float top) {
        MenuTheme.fill(g, 0, 0, MAP, MAP, 16, PANEL_COLOR);
        Vec3 centre = minecraft.gameRenderer.getMainCamera().position();
        int half = MAP / 2;
        for (int ring = 2; ring >= 1; ring--) {
            int r = (half - 12) * ring / 2;
            MenuTheme.fill(g, half - r, half - r, r * 2, r * 2, r, 0x0CFFFFFF);
        }
        MenuTheme.fill(g, half, 12, 1, MAP - 24, 0, 0x18FFFFFF);
        MenuTheme.fill(g, 12, half, MAP - 24, 1, 0, 0x18FFFFFF);
        label(g, "N", half - 3, 10, DIM);
        label(g, (int) MAP_RANGE + " m", MAP - 40, MAP - 14, DIM);
        CameraPath path = player.path();
        if (!path.keys().isEmpty()) {
            for (int t = path.keys().firstKey(); t <= path.keys().lastKey(); t += 4) {
                CameraPath.Key point = path.sample(t);
                dot(g, centre, point.x(), point.z(), 3, MenuTheme.accent());
            }
            for (CameraPath.Key key : path.keys().values()) dot(g, centre, key.x(), key.z(), 7, INK);
        }
        List<AbstractClientPlayer> players = player.players();
        String watched = player.viewName();
        Vec3 from = centre;
        for (AbstractClientPlayer p : players) {
            if (p.getName().getString().equals(watched)) from = p.position();
        }
        for (AbstractClientPlayer p : players) {
            dot(g, centre, p.getX(), p.getZ(), 9,
                    p.getName().getString().equals(watched) ? MenuTheme.accent() : 0xFFFB923C);
        }
        MenuTheme.fill(g, MAP / 2 - 3, MAP / 2 - 3, 6, 6, 3, 0xFF7DD3FC);

        int row = MAP + 6;
        for (int i = 0; i < Math.min(6, players.size()); i++) {
            AbstractClientPlayer p = players.get(i);
            String name = p.getName().getString();
            MenuTheme.fill(g, 0, row, MAP, 22, 8, name.equals(watched)
                    ? MenuTheme.alpha(MenuTheme.accent(), 190) : PANEL_COLOR);
            label(g, MenuTheme.fit(font, name, 130, MenuTheme.FONT_SMALL), 10, row + 11, INK);
            String away = String.format("%.1f m", p.position().distanceTo(from));
            label(g, away, MAP - 10 - MenuTheme.width(font, away, MenuTheme.FONT_SMALL), row + 11, DIM);
            zones.add(new Zone(left, top + row * scale, MAP * scale, 22 * scale, () -> player.view(p)));
            row += 25;
        }
    }

    private void dot(GuiGraphics g, Vec3 centre, double x, double z, int size, int color) {
        double px = (x - centre.x) / MAP_RANGE * (MAP / 2.0);
        double pz = (z - centre.z) / MAP_RANGE * (MAP / 2.0);
        if (Math.abs(px) > MAP / 2.0 - 8 || Math.abs(pz) > MAP / 2.0 - 8) return;
        MenuTheme.fill(g, (int) (MAP / 2.0 + px) - size / 2, (int) (MAP / 2.0 + pz) - size / 2, size, size,
                size / 2, color);
    }

    private void label(GuiGraphics g, String text, int x, int y, int color) {
        MenuTheme.text(g, font, text, x, y, color, MenuTheme.FONT_SMALL);
    }

    private int button(GuiGraphics g, int x, int y, int w, String text, boolean strong, int mx, int my,
            Runnable action) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + 30;
        MenuTheme.fill(g, x, y, w, 30, 9, strong ? MenuTheme.alpha(MenuTheme.accent(), hover ? 240 : 195)
                : hover ? 0x38FFFFFF : 0x1CFFFFFF);
        String shown = MenuTheme.fit(font, text, w - 10, MenuTheme.FONT_SMALL);
        label(g, shown, x + (w - MenuTheme.width(font, shown, MenuTheme.FONT_SMALL)) / 2, y + 15, INK);
        zones.add(new Zone(panelLeft + x * scale, panelTop + y * scale, w * scale, 30 * scale, action));
        return x + w + 6;
    }

    private static int x(int tick, int length) {
        return TRACK_X + (int) ((long) TRACK_W * Math.max(0, Math.min(length, tick)) / length);
    }

    private static String speed(float speed) {
        return (speed == (int) speed ? String.valueOf((int) speed) : String.valueOf(speed)) + "x";
    }

    private static void step(ReplayPlayer player, int ticks) {
        player.setPaused(true);
        player.seek(player.position() + ticks);
    }

    private int tickAt(double mouseX) {
        double x = (mouseX - panelLeft) / scale;
        double share = Math.max(0, Math.min(1, (x - TRACK_X) / TRACK_W));
        return (int) Math.round(share * ReplayPlayer.get().length());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            for (Zone zone : List.copyOf(zones)) {
                if (event.x() >= zone.x() && event.x() < zone.x() + zone.w()
                        && event.y() >= zone.y() && event.y() < zone.y() + zone.h()) {
                    zone.click().run();
                    return true;
                }
            }
            double y = (event.y() - panelTop) / scale;
            if (y >= 10 && y < 58) {
                scrubbing = tickAt(event.x());
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (scrubbing < 0) return super.mouseDragged(event, dragX, dragY);
        scrubbing = tickAt(event.x());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (scrubbing < 0) return super.mouseReleased(event);
        // Going back rebuilds the world, so it happens once, where the drag ends.
        int to = scrubbing;
        scrubbing = -1;
        ReplayPlayer.get().seek(to);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        ReplayPlayer player = ReplayPlayer.get();
        switch (event.key()) {
            case GLFW.GLFW_KEY_SPACE -> player.setPaused(!player.paused());
            case GLFW.GLFW_KEY_LEFT -> player.seek(player.position() - 100);
            case GLFW.GLFW_KEY_RIGHT -> player.seek(player.position() + 100);
            case GLFW.GLFW_KEY_COMMA -> step(player, -1);
            case GLFW.GLFW_KEY_PERIOD -> step(player, 1);
            case GLFW.GLFW_KEY_K -> player.addKey();
            case GLFW.GLFW_KEY_P -> player.setFollowingPath(!player.followingPath());
            default -> {
                return super.keyPressed(event);
            }
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
