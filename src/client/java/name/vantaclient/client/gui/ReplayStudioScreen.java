package name.vantaclient.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.replay.ReplayExporter;
import name.vantaclient.client.replay.ReplayFiles;
import name.vantaclient.client.replay.ReplayHud;
import name.vantaclient.client.replay.ReplayPlayer;
import name.vantaclient.client.replay.ReplayProject;
import name.vantaclient.client.replay.ReplayTools;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The replay editor. The world fills the screen and shows what the video will show; the timeline of
 * clips runs along the bottom, and the panel on the right changes the selected clip or the world.
 */
public final class ReplayStudioScreen extends Screen implements VantaCompose.Screen {
    private static final int TIMELINE = 176;
    private static final int PANEL = 248;
    private static final int PANEL_COLOR = 0xEE100E18;
    private static final int INK = 0xFFF4F2FA;
    private static final int DIM = 0xFF9C98B0;
    private static final int FAINT = 0x16FFFFFF;

    private record Icon(ItemStack stack, int x, int y) {}

    private record Zone(float x, float y, float w, float h, Runnable click) {}

    private enum Drag { NONE, SCRUB, TRIM_START, TRIM_END }

    private final List<Zone> zones = new ArrayList<>();
    private final List<Icon> icons = new ArrayList<>();
    private float scale = 1;
    private int w;
    private int h;

    private boolean worldTab;
    private Drag drag = Drag.NONE;
    private int dragClip;
    private double dragTime = -1;
    private double dragFrom;
    private double zoom = 1;
    private double offset;
    private String blockQuery = "";
    private String nameQuery = "";
    /** Which text box typing goes to: 0 none, 1 block search, 2 player name. */
    private int typing;

    private boolean exportOpen;
    private int shape;
    private int size = 1;
    private int fps = 1;
    private int quality;

    public ReplayStudioScreen() {
        super(Component.literal("Replay Studio"));
        ReplayPlayer.get().setFlying(false);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        // The replay is what is being edited, so nothing dims or blurs it.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        ReplayPlayer player = ReplayPlayer.get();
        if (!player.active()) {
            minecraft.gui.setScreen(null);
            return;
        }
        scale = Math.min(width / 900.0f, height / 500.0f);
        w = (int) (width / scale);
        h = (int) (height / scale);
        zones.clear();
        icons.clear();
        int mx = (int) (mouseX / scale);
        int my = (int) (mouseY / scale);
        Vg.enter();
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        try {
            if (ReplayExporter.current() != null) {
                exporting(g, ReplayExporter.current(), mx, my);
            } else {
                topBar(g, player, mx, my);
                panel(g, player, mx, my);
                timeline(g, player, mx, my);
                if (exportOpen) exportDialog(g, player, mx, my);
            }
        } finally {
            g.pose().popMatrix();
            Vg.exit();
        }
        // Item pictures go over the vector shapes, so they are drawn after them.
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        for (Icon icon : icons) {
            g.pose().pushMatrix();
            g.pose().translate(icon.x(), icon.y());
            g.item(icon.stack(), 0, 0);
            g.pose().popMatrix();
        }
        g.pose().popMatrix();
    }

    // ---- top bar ---------------------------------------------------------------------------------

    private void topBar(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        MenuTheme.fill(g, 8, 8, w - 16, 38, 12, PANEL_COLOR);
        button(g, 14, 12, 110, 30, "Back to game", false, mx, my, player::exit);
        label(g, MenuTheme.fit(font, player.info().name(), w - 520, MenuTheme.FONT_SMALL), 136, 27, INK);
        ReplayProject project = player.project();
        button(g, w - 306, 12, 62, 30, "Undo", false, project.canUndo(), mx, my, player::undo);
        button(g, w - 238, 12, 62, 30, "Redo", false, project.canRedo(), mx, my, player::redo);
        button(g, w - 142, 12, 128, 30, "Export video", true, mx, my, () -> {
            player.setPaused(true);
            exportOpen = !exportOpen;
        });
    }

    // ---- right panel -----------------------------------------------------------------------------

    private void panel(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        int x = w - PANEL - 8;
        int y = 52;
        int height = h - y - TIMELINE - 14;
        MenuTheme.fill(g, x, y, PANEL, height, 14, PANEL_COLOR);
        button(g, x + 8, y + 8, 113, 28, "This clip", !worldTab, mx, my, () -> worldTab = false);
        button(g, x + 127, y + 8, 113, 28, "World", worldTab, mx, my, () -> worldTab = true);
        if (worldTab) worldPanel(g, player, x + 12, y + 46, height - 54, mx, my);
        else clipPanel(g, player, x + 12, y + 46, height - 54, mx, my);
    }

    private void clipPanel(GuiGraphicsExtractor g, ReplayPlayer player, int x, int y, int height, int mx, int my) {
        ReplayProject project = player.project();
        int index = player.clipIndex();
        ReplayProject.Clip clip = player.clip();
        label(g, "Speed", x, y + 6, DIM);
        int cx = x;
        for (float speed : ReplayProject.SPEEDS) {
            button(g, cx, y + 14, 35, 24, speed(speed), clip.speed() == speed, mx, my, () -> {
                project.set(index, clip.speed(speed));
                player.saveProject();
            });
            cx += 38;
        }
        label(g, "Camera", x, y + 52, DIM);
        int row = y + 60;
        for (ReplayProject.Cam cam : ReplayProject.Cam.values()) {
            button(g, x, row, 224, 24, cam.label, clip.cam() == cam, mx, my, () -> {
                project.set(index, clip.camera(cam));
                player.saveProject();
            });
            row += 27;
        }
        label(g, clip.cam().about, x, row + 8, DIM);
        row += 20;
        if (clip.cam() == ReplayProject.Cam.SHOT || clip.cam() == ReplayProject.Cam.PATH) {
            boolean path = clip.cam() == ReplayProject.Cam.PATH;
            button(g, x, row, 224, 28, path ? "Fly there and add a key" : "Fly and frame the shot", true, mx, my,
                    this::fly);
            row += 32;
            if (path && !player.path().keys().isEmpty()) {
                button(g, x, row, 110, 24, "Remove key", false, mx, my, player::removeKey);
                button(g, x + 114, row, 110, 24, player.path().smooth() ? "Curved" : "Straight", false, mx, my, () -> {
                    player.path().setSmooth(!player.path().smooth());
                    player.savePath();
                });
            }
        } else {
            AbstractClientPlayer subject = player.subject();
            for (AbstractClientPlayer each : player.players()) {
                if (row + 24 > y + height) break;
                button(g, x, row, 224, 24, each.getName().getString(), each == subject, mx, my, () -> {
                    project.set(index, clip.target(each.getUUID()));
                    player.saveProject();
                });
                row += 27;
            }
        }
    }

    private void worldPanel(GuiGraphicsExtractor g, ReplayPlayer player, int x, int y, int height, int mx, int my) {
        int col = 0;
        for (ReplayTools.Tool tool : ReplayTools.Tool.values()) {
            button(g, x + col % 2 * 114, y + col / 2 * 28, 110, 24, tool.label, ReplayTools.tool() == tool, mx, my,
                    () -> ReplayTools.tool(tool));
            col++;
        }
        int row = y + 60;
        label(g, ReplayTools.tool().about, x, row + 4, DIM);
        row += 16;
        button(g, x, row, 224, 26, "Fly in and edit", true, mx, my, this::fly);
        row += 30;
        button(g, x, row, 224, 22, ReplayTools.fromHere() ? "Changes start at the playhead"
                : "Changes apply to the whole replay", false, mx, my, ReplayTools::toggleFromHere);
        row += 28;

        if (ReplayTools.tool() == ReplayTools.Tool.PLACE) {
            Block chosen = ReplayTools.block().getBlock();
            label(g, "Block: " + MenuTheme.fit(font, chosen.getName().getString(), 170, MenuTheme.FONT_SMALL), x,
                    row + 4, INK);
            field(g, x, row + 14, 224, blockQuery, "Search blocks", 1, mx, my);
            row += 44;
            String needle = blockQuery.toLowerCase(Locale.ROOT);
            for (Block block : BuiltInRegistries.BLOCK) {
                if (row + 22 > y + height) break;
                ItemStack stack = new ItemStack(block);
                if (stack.isEmpty() || !block.getName().getString().toLowerCase(Locale.ROOT).contains(needle)) continue;
                button(g, x, row, 224, 21, "", chosen == block, mx, my,
                        () -> ReplayTools.block(block.defaultBlockState()));
                label(g, MenuTheme.fit(font, block.getName().getString(), 190, MenuTheme.FONT_SMALL), x + 28,
                        row + 11, INK);
                icon(stack, x + 5, row + 2);
                row += 23;
            }
        } else if (ReplayTools.tool() == ReplayTools.Tool.PLAYER) {
            label(g, "Who", x, row + 4, DIM);
            row += 14;
            for (AbstractClientPlayer each : player.players()) {
                if (row + 80 > y + height) break;
                button(g, x, row, 224, 22, "Copy of " + each.getName().getString(),
                        each.getUUID().equals(ReplayTools.copyOf()), mx, my,
                        () -> ReplayTools.copyOf(each.getUUID()));
                row += 25;
            }
            field(g, x, row, 224, nameQuery, "Or type any username", 2, mx, my);
            button(g, x, row + 30, 224, 22, ReplayTools.sneaking() ? "Sneaking" : "Standing", false, mx, my,
                    ReplayTools::toggleSneaking);
        } else {
            label(g, player.project().changes().size() + " changes in this edit", x, row + 4, DIM);
            label(g, "Your recording itself stays as it was.", x, row + 18, DIM);
        }
    }

    // ---- timeline --------------------------------------------------------------------------------

    private double pixelsPerTick(ReplayProject project) {
        return (w - 44) / Math.max(20, project.duration()) * zoom;
    }

    private int timeX(ReplayProject project, double time) {
        return 22 + (int) Math.round((time - offset) * pixelsPerTick(project));
    }

    private double timeAt(ReplayProject project, double x) {
        return offset + (x - 22) / pixelsPerTick(project);
    }

    private void timeline(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        ReplayProject project = player.project();
        int top = h - TIMELINE - 8;
        MenuTheme.fill(g, 8, top, w - 16, TIMELINE, 14, PANEL_COLOR);
        double time = dragTime >= 0 && drag == Drag.SCRUB ? dragTime : player.time();
        double visible = Math.max(20, project.duration()) / zoom;
        if (!player.paused() && (time < offset || time > offset + visible)) offset = time;
        offset = Math.max(0, Math.min(Math.max(0, project.duration() - visible), offset));
        int selected = player.clipIndex();

        int x = 16;
        int y = top + 8;
        x = button(g, x, y, 70, 28, player.paused() ? "Play" : "Pause", true, mx, my,
                () -> player.setPaused(!player.paused()));
        label(g, clock(time) + " / " + clock(project.duration()), x + 4, y + 14, INK);
        x += 110;
        x = button(g, x, y, 54, 28, "Split", false, mx, my, () -> {
            if (project.split(player.time())) {
                player.jump(project.locate(player.time()).clip(), player.position());
                player.saveProject();
            }
        });
        x = button(g, x, y, 60, 28, "Delete", false, project.clips().size() > 1, mx, my, () -> delete(player));
        x = button(g, x, y, 54, 28, "Copy", false, mx, my, () -> {
            project.duplicate(selected);
            player.saveProject();
        });
        x = button(g, x, y, 30, 28, "<", false, selected > 0, mx, my, () -> shift(player, -1));
        x = button(g, x, y, 30, 28, ">", false, selected + 1 < project.clips().size(), mx, my,
                () -> shift(player, 1));
        x += 8;
        x = button(g, x, y, 84, 28, "Prev mark", false, !player.markers().isEmpty(), mx, my,
                () -> player.jumpToMarker(-1));
        button(g, x, y, 84, 28, "Next mark", false, !player.markers().isEmpty(), mx, my,
                () -> player.jumpToMarker(1));
        button(g, w - 130, y, 30, 28, "-", false, zoom > 1, mx, my, () -> zoom = Math.max(1, zoom / 1.6));
        button(g, w - 94, y, 30, 28, "+", false, zoom < 40, mx, my, () -> zoom = Math.min(40, zoom * 1.6));
        button(g, w - 58, y, 42, 28, "Fit", false, mx, my, () -> {
            zoom = 1;
            offset = 0;
        });

        // Ruler.
        int ruler = top + 44;
        double step = 20;
        while (step * pixelsPerTick(project) < 56) step *= 2;
        for (double t = Math.ceil(offset / step) * step; t <= offset + visible; t += step) {
            int at = timeX(project, t);
            MenuTheme.fill(g, at, ruler + 10, 1, 5, 0, 0x50FFFFFF);
            label(g, clock(t), at + 3, ruler + 6, DIM);
        }

        int track = top + 62;
        double start = 0;
        for (int i = 0; i < project.clips().size(); i++) {
            ReplayProject.Clip clip = project.clips().get(i);
            int left = Math.max(12, timeX(project, start));
            int right = Math.min(w - 12, timeX(project, start + clip.length()));
            double begins = start;
            start += clip.length();
            if (right - left < 2) continue;
            int color = color(clip.cam());
            boolean chosen = i == selected;
            if (chosen) MenuTheme.fill(g, left - 2, track - 2, right - left + 3, 58, 10, INK);
            MenuTheme.fill(g, left, track, right - left - 1, 54, 8, MenuTheme.alpha(color, chosen ? 235 : 150));
            if (right - left > 44) {
                label(g, MenuTheme.fit(font, clip.cam().label, right - left - 14, MenuTheme.FONT_SMALL), left + 8,
                        track + 16, INK);
                label(g, speed(clip.speed()) + "  " + clock(clip.length()), left + 8, track + 38, INK);
            }
            if (chosen) {
                MenuTheme.fill(g, left + 1, track + 14, 4, 26, 2, INK);
                MenuTheme.fill(g, right - 6, track + 14, 4, 26, 2, INK);
            }
            // Marked moments and camera keys inside this clip.
            for (ReplayFiles.Marker marker : player.markers()) {
                if (marker.tick() < clip.in() || marker.tick() >= clip.out()) continue;
                int at = timeX(project, begins + (marker.tick() - clip.in()) / (double) clip.speed());
                if (at < left || at > right) continue;
                MenuTheme.fill(g, at - 2, track + 57, 5, 9, 2, ReplayHud.markerColor(marker.kind()));
                if (my >= track + 54 && my < track + 70 && Math.abs(mx - at) < 5) {
                    label(g, marker.label(), at - 20, track - 8, INK);
                }
            }
            if (clip.cam() == ReplayProject.Cam.PATH) {
                for (int key : player.path().keys().subMap(clip.in(), true, clip.out(), true).keySet()) {
                    int at = timeX(project, begins + (key - clip.in()) / (double) clip.speed());
                    if (at >= left && at <= right) MenuTheme.fill(g, at - 4, track + 44, 8, 8, 2, INK);
                }
            }
        }
        int head = timeX(project, time);
        if (head >= 12 && head <= w - 12) {
            MenuTheme.fill(g, head - 1, ruler + 4, 3, 82, 1, INK);
            MenuTheme.fill(g, head - 6, ruler, 12, 12, 6, INK);
        }
        label(g, "Space play   S split   Del remove   Ctrl+Z undo   Scroll to move, Ctrl+scroll to zoom   "
                + "Drag a clip's edges to trim it", 16, top + TIMELINE - 12, DIM);
    }

    // ---- export ----------------------------------------------------------------------------------

    private void exportDialog(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        // The dialog takes every click, so the editor behind it cannot be changed by accident.
        zones.clear();
        icons.clear();
        int x = w / 2 - 190;
        int y = h / 2 - 150;
        MenuTheme.fill(g, 0, 0, w, h, 0, 0x90000000);
        MenuTheme.fill(g, x, y, 380, 300, 18, 0xFF14121E);
        MenuTheme.text(g, font, "Export video", x + 20, y + 26, INK, MenuTheme.FONT_HEADING);
        choice(g, x, y + 52, "Shape", new String[] {"As played", "16:9", "9:16", "1:1"}, shape, mx, my,
                value -> shape = value);
        choice(g, x, y + 92, "Size", new String[] {"Window", "1080p", "720p"}, size, mx, my, value -> size = value);
        choice(g, x, y + 132, "Frames", new String[] {"30 fps", "60 fps"}, fps, mx, my, value -> fps = value);
        choice(g, x, y + 172, "Quality", new String[] {"Standard", "High"}, quality, mx, my,
                value -> quality = value);
        label(g, clock(player.project().duration()) + " of video. " + ReplayExporter.encoderName()
                + ", no sound yet.", x + 20, y + 218, DIM);
        label(g, "Frames are never larger than the window.", x + 20, y + 232, DIM);
        button(g, x + 20, y + 250, 100, 34, "Cancel", false, mx, my, () -> exportOpen = false);
        button(g, x + 220, y + 250, 140, 34, "Export", true, mx, my, () -> {
            double[] aspects = {0, 16 / 9.0, 9 / 16.0, 1};
            int[] sizes = {0, 1080, 720};
            exportOpen = !ReplayExporter.start(new ReplayExporter.Settings(aspects[shape], sizes[size],
                    fps == 0 ? 30 : 60, quality == 1));
        });
    }

    private void exporting(GuiGraphicsExtractor g, ReplayExporter export, int mx, int my) {
        int x = w / 2 - 210;
        int y = h - 110;
        MenuTheme.fill(g, x, y, 420, 92, 16, PANEL_COLOR);
        label(g, "Exporting  " + export.frame() + " of " + export.frames() + " frames", x + 18, y + 22, INK);
        MenuTheme.fill(g, x + 18, y + 38, 384, 8, 4, FAINT);
        MenuTheme.fill(g, x + 18, y + 38, Math.max(8, Math.round(384 * export.progress())), 8, 4, MenuTheme.accent());
        button(g, x + 302, y + 54, 100, 28, "Cancel", false, mx, my, export::cancel);
        label(g, "Leave this open until it finishes.", x + 18, y + 68, DIM);
    }

    private void choice(GuiGraphicsExtractor g, int x, int y, String name, String[] options, int chosen, int mx, int my,
            java.util.function.IntConsumer pick) {
        label(g, name, x + 20, y + 14, DIM);
        int width = 268 / options.length;
        for (int i = 0; i < options.length; i++) {
            int value = i;
            button(g, x + 92 + i * width, y, width - 4, 28, options[i], i == chosen, mx, my, () -> pick.accept(value));
        }
    }

    // ---- actions ---------------------------------------------------------------------------------

    private void fly() {
        ReplayPlayer.get().setPaused(true);
        ReplayPlayer.get().setFlying(true);
        minecraft.gui.setScreen(null);
    }

    private void delete(ReplayPlayer player) {
        int index = player.clipIndex();
        double at = player.project().startOf(index);
        if (!player.project().delete(index)) return;
        player.jump(Math.min(index, player.project().clips().size() - 1), 0);
        player.seekTime(at);
        player.saveProject();
    }

    private void shift(ReplayPlayer player, int by) {
        int index = player.clipIndex();
        if (player.project().move(index, by)) {
            player.jump(index + by, player.position());
            player.saveProject();
        }
    }

    // ---- input -----------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        ReplayPlayer player = ReplayPlayer.get();
        double x = event.x() / scale;
        double y = event.y() / scale;
        if (event.button() == 0) {
            typing = 0;
            for (Zone zone : List.copyOf(zones)) {
                if (x >= zone.x() && x < zone.x() + zone.w() && y >= zone.y() && y < zone.y() + zone.h()) {
                    zone.click().run();
                    return true;
                }
            }
        }
        if (ReplayExporter.current() != null || exportOpen || !player.active()) return true;
        ReplayProject project = player.project();
        int top = h - TIMELINE - 8;
        if (y >= top) {
            if (event.button() != 0 || y >= top + TIMELINE - 22) return true;
            if (y >= top + 62 && y < top + 118) {
                // An edge of the selected clip starts a trim; anywhere else selects.
                int index = player.clipIndex();
                ReplayProject.Clip clip = player.clip();
                double start = project.startOf(index);
                boolean left = Math.abs(x - timeX(project, start)) < 9;
                if (left || Math.abs(x - timeX(project, start + clip.length())) < 9) {
                    project.remember();
                    drag = left ? Drag.TRIM_START : Drag.TRIM_END;
                    dragClip = index;
                    dragFrom = x;
                    return true;
                }
            }
            if (y >= top + 44) {
                drag = Drag.SCRUB;
                scrub(player, x);
            }
            return true;
        }
        if (x >= w - PANEL - 8 && y >= 52 || y < 46) return true;
        // The world: the chosen tool acts where the pointer is.
        ReplayTools.Tool tool = worldTab ? ReplayTools.tool() : ReplayTools.Tool.LOOK;
        if (event.button() == 1 && worldTab) tool = ReplayTools.Tool.BREAK;
        if (tool != ReplayTools.Tool.LOOK) {
            var camera = minecraft.gameRenderer.mainCamera();
            ReplayTools.use(camera.position(), ray(event.x(), event.y()), tool);
        }
        return true;
    }

    /** The direction in the world under a point of the screen. */
    private Vec3 ray(double x, double y) {
        var camera = minecraft.gameRenderer.mainCamera();
        var key = ReplayPlayer.get().camera(1);
        double fov = key != null ? key.fov() : minecraft.options.fov().get();
        double tan = Math.tan(Math.toRadians(fov) / 2);
        double across = (x / width * 2 - 1) * tan * width / height;
        double up = (1 - y / height * 2) * tan;
        Vec3 forward = new Vec3(camera.forwardVector());
        return forward.add(new Vec3(camera.leftVector()).scale(-across)).add(new Vec3(camera.upVector()).scale(up));
    }

    private void scrub(ReplayPlayer player, double x) {
        dragTime = Math.max(0, Math.min(player.project().duration(), timeAt(player.project(), x)));
        // Moving forward is cheap and shows at once; going back rebuilds the world, so it waits for release.
        if (dragTime > player.time() && dragTime - player.time() < 100) player.seekTime(dragTime);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        ReplayPlayer player = ReplayPlayer.get();
        double x = event.x() / scale;
        if (drag == Drag.SCRUB) {
            scrub(player, x);
        } else if (drag == Drag.TRIM_START || drag == Drag.TRIM_END) {
            ReplayProject project = player.project();
            ReplayProject.Clip clip = project.clips().get(dragClip);
            int ticks = (int) ((x - dragFrom) / pixelsPerTick(project) * clip.speed());
            if (ticks != 0) {
                project.trim(dragClip, drag == Drag.TRIM_START,
                        (drag == Drag.TRIM_START ? clip.in() : clip.out()) + ticks);
                dragFrom = x;
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        ReplayPlayer player = ReplayPlayer.get();
        if (player.active()) {
            if (drag == Drag.SCRUB && dragTime >= 0) {
                player.seekTime(dragTime);
            } else if (drag == Drag.TRIM_START || drag == Drag.TRIM_END) {
                ReplayProject.Clip clip = player.project().clips().get(dragClip);
                player.jump(dragClip, drag == Drag.TRIM_START ? clip.in() : clip.out() - 1);
                player.saveProject();
            }
        }
        drag = Drag.NONE;
        dragTime = -1;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!ReplayPlayer.get().active()) return false;
        if (minecraft.hasControlDown()) {
            zoom = Math.max(1, Math.min(40, zoom * Math.pow(1.25, scrollY)));
        } else {
            offset -= scrollY * ReplayPlayer.get().project().duration() / zoom / 10;
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        ReplayPlayer player = ReplayPlayer.get();
        if (!player.active()) return super.keyPressed(event);
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (ReplayExporter.current() != null) return true;
            if (exportOpen) exportOpen = false;
            else fly();
            return true;
        }
        if (ReplayExporter.current() != null || exportOpen) return true;
        if (typing != 0) {
            if (event.key() == InputConstants.KEY_BACKSPACE) {
                if (typing == 1 && !blockQuery.isEmpty()) blockQuery = blockQuery.substring(0, blockQuery.length() - 1);
                if (typing == 2 && !nameQuery.isEmpty()) {
                    nameQuery = nameQuery.substring(0, nameQuery.length() - 1);
                    ReplayTools.name(nameQuery);
                }
            }
            if (event.key() == InputConstants.KEY_RETURN) typing = 0;
            return true;
        }
        ReplayProject project = player.project();
        boolean control = (event.modifiers() & (InputConstants.MOD_CONTROL | InputConstants.MOD_SUPER)) != 0;
        switch (event.key()) {
            case InputConstants.KEY_SPACE -> player.setPaused(!player.paused());
            case InputConstants.KEY_LEFT -> player.seekTime(player.time() - 20);
            case InputConstants.KEY_RIGHT -> player.seekTime(player.time() + 20);
            case InputConstants.KEY_COMMA -> step(player, -1);
            case InputConstants.KEY_PERIOD -> step(player, 1);
            case InputConstants.KEY_S -> {
                if (project.split(player.time())) player.saveProject();
            }
            case InputConstants.KEY_DELETE, InputConstants.KEY_BACKSPACE -> delete(player);
            case InputConstants.KEY_Z -> {
                if (control) player.undo();
            }
            case InputConstants.KEY_Y -> {
                if (control) player.redo();
            }
            default -> {
                return super.keyPressed(event);
            }
        }
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        int code = event.codepoint();
        if (typing == 0 || code < 32 || code == 127) return false;
        if (typing == 1 && blockQuery.length() < 24) blockQuery += Character.toString(code);
        if (typing == 2 && nameQuery.length() < 16) {
            nameQuery += Character.toString(code);
            ReplayTools.name(nameQuery);
        }
        return true;
    }

    private static void step(ReplayPlayer player, int ticks) {
        player.setPaused(true);
        player.seekTime(player.time() + ticks);
    }

    @Override
    public void removed() {
        // Closing any other way than "fly" still leaves the replay usable with free flight.
        if (ReplayPlayer.get().active() && ReplayExporter.current() == null) ReplayPlayer.get().setFlying(true);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- drawing helpers -------------------------------------------------------------------------

    private void icon(ItemStack stack, int x, int y) {
        icons.add(new Icon(stack, x, y));
    }

    private void field(GuiGraphicsExtractor g, int x, int y, int width, String text, String hint, int which, int mx, int my) {
        MenuTheme.fill(g, x, y, width, 26, 8, typing == which ? 0x30FFFFFF : FAINT);
        label(g, text.isEmpty() ? hint : text + (typing == which ? "_" : ""), x + 10, y + 13,
                text.isEmpty() ? DIM : INK);
        zones.add(new Zone(x, y, width, 26, () -> typing = which));
    }

    private void label(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        MenuTheme.text(g, font, text, x, y, color, MenuTheme.FONT_SMALL);
    }

    private int button(GuiGraphicsExtractor g, int x, int y, int width, int height, String text, boolean strong, int mx,
            int my, Runnable action) {
        return button(g, x, y, width, height, text, strong, true, mx, my, action);
    }

    private int button(GuiGraphicsExtractor g, int x, int y, int width, int height, String text, boolean strong,
            boolean enabled, int mx, int my, Runnable action) {
        boolean hover = enabled && mx >= x && mx < x + width && my >= y && my < y + height;
        MenuTheme.fill(g, x, y, width, height, 8, strong ? MenuTheme.alpha(MenuTheme.accent(), hover ? 245 : 200)
                : hover ? 0x3CFFFFFF : FAINT);
        String shown = MenuTheme.fit(font, text, width - 6, MenuTheme.FONT_SMALL);
        label(g, shown, x + (width - MenuTheme.width(font, shown, MenuTheme.FONT_SMALL)) / 2, y + height / 2,
                enabled ? INK : 0xFF5C586C);
        if (enabled) zones.add(new Zone(x, y, width, height, action));
        return x + width + 5;
    }

    private static int color(ReplayProject.Cam cam) {
        return switch (cam) {
            case SHOT -> 0xFF4C6FFF;
            case PATH -> 0xFF8B5CF6;
            case POV -> 0xFF0EA5A4;
            case FOLLOW -> 0xFFE0762B;
            case ORBIT -> 0xFFD6457A;
        };
    }

    private static String speed(float speed) {
        return (speed == (int) speed ? String.valueOf((int) speed) : String.valueOf(speed).replaceFirst("^0", "")) + "x";
    }

    private static String clock(double ticks) {
        double seconds = Math.max(0, ticks) / 20;
        return String.format(Locale.ROOT, "%d:%04.1f", (int) (seconds / 60), seconds % 60);
    }
}
