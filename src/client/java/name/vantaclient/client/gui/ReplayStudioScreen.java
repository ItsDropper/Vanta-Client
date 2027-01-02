package name.vantaclient.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.client.gui.compose.VantaCompose;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.replay.CameraPath;
import name.vantaclient.client.replay.ReplayExporter;
import name.vantaclient.client.replay.ReplayFiles;
import name.vantaclient.client.replay.ReplayFrames;
import name.vantaclient.client.replay.ReplayHud;
import name.vantaclient.client.replay.ReplayPlayer;
import name.vantaclient.client.replay.ReplayProject;
import name.vantaclient.client.replay.ReplayProject.Cam;
import name.vantaclient.client.replay.ReplayTools;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.DoubleConsumer;

/**
 * The replay editor: players on the left, the picture in the middle, its settings on the right and the
 * clips along the bottom. The picture is exactly what the video will show, and is moved by dragging it.
 */
public final class ReplayStudioScreen extends Screen implements VantaCompose.Screen {
    private static final int GAP = 6;
    private static final int TOP = 36;
    private static final int LEFT = 176;
    private static final int RIGHT = 212;
    private static final int BOTTOM = 150;
    private static final int TRANSPORT = 34;
    private static final int BACK = 0xFF0B0A11;
    private static final int PANEL = 0xFF15131D;
    private static final int INK = 0xFFF4F2FA;
    private static final int DIM = 0xFF9C98B0;
    private static final int OFF = 0xFF57536A;
    private static final int FAINT = 0x14FFFFFF;
    private static final String[] SHAPES = {"As played", "16:9", "9:16", "1:1"};
    private static final double[] ASPECTS = {0, 16 / 9.0, 9 / 16.0, 1};

    /** Something the game draws rather than the vector renderer: an item or a player's face. */
    private record Picture(ItemStack item, PlayerSkin face, int x, int y, int size, int background) {}

    private record Zone(int x, int y, int w, int h, Runnable click) {
        boolean holds(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private record Slider(int x, int y, int w, int h, double min, double max, DoubleConsumer set) {
        void to(double px) {
            set.accept(min + Math.max(0, Math.min(1, (px - x) / w)) * (max - min));
        }
    }

    private enum Drag { NONE, SCRUB, TRIM_START, TRIM_END, REORDER, VIEW, SLIDER }

    private final List<Zone> zones = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();
    private final List<Picture> pictures = new ArrayList<>();
    private String tip;
    private float scale = 1;
    private int w;
    private int h;
    /** Where the world is shown. */
    private int px;
    private int py;
    private int pw;
    private int ph;

    private boolean worldTab;
    private Drag drag = Drag.NONE;
    private Slider slider;
    private int pressedButton;
    private double pressX;
    private double pressY;
    private double mouse;
    private boolean moved;
    private int dragClip;
    private ReplayProject.Clip dragStart;
    private double dragTime = -1;
    private double zoom = 1;
    private double offset;
    private double pixelsPerTick = 1;
    private int playerScroll;
    private int blockScroll;
    private String blockQuery = "";
    private String nameQuery = "";
    /** Which text box typing goes to: 0 none, 1 block search, 2 player name. */
    private int typing;
    private String blocksFor;
    private List<Block> blocks = List.of();
    private long lastFrame;
    private long lastNudge;
    private long leaveAsked;

    private boolean exportOpen;
    private int shape;
    private int size = 1;
    private int fps = 1;
    private int quality;

    public ReplayStudioScreen() {
        super(Component.literal("Replay Studio"));
        ReplayPlayer.get().setFlying(false);
    }

    /** The editor opened on the world's own tools, for coming back from flight. */
    public static ReplayStudioScreen inWorld() {
        ReplayStudioScreen screen = new ReplayStudioScreen();
        screen.worldTab = true;
        return screen;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // The editor paints its own.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        ReplayPlayer player = ReplayPlayer.get();
        if (!player.active()) {
            minecraft.gui.setScreen(null);
            return;
        }
        scale = Math.min(width / 960.0f, height / 540.0f);
        w = Math.round(width / scale);
        h = Math.round(height / scale);
        int mx = (int) (mouseX / scale);
        int my = (int) (mouseY / scale);
        boolean exporting = ReplayExporter.current() != null;
        List<Picture> before = List.copyOf(pictures);
        zones.clear();
        sliders.clear();
        pictures.clear();
        tip = null;
        if (!exporting) {
            layout();
            nudge(player);
            // The world fills the window behind the editor, so it is covered and shown again in the middle.
            g.fill(0, 0, width, height, BACK);
            g.pose().pushMatrix();
            g.pose().scale(scale, scale);
            ReplayFrames.drawPreview(g, px, py, pw, ph);
            g.pose().popMatrix();
        }
        Vg.enter();
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        try {
            if (exporting) {
                exporting(g, ReplayExporter.current(), mx, my);
            } else {
                // The vector layer lies over the game's, so it leaves openings where pictures were last frame.
                if (!exportOpen) {
                    for (Picture picture : before) Vg.hole(g, picture.x(), picture.y(), picture.size(), picture.size());
                }
                topBar(g, player, mx, my);
                MenuTheme.fill(g, GAP, TOP + GAP, LEFT, h - TOP - BOTTOM - GAP * 3, 10, PANEL);
                MenuTheme.fill(g, w - RIGHT - GAP, TOP + GAP, RIGHT, h - TOP - BOTTOM - GAP * 3, 10, PANEL);
                players(g, player, mx, my);
                if (worldTab) worldPanel(g, player, mx, my);
                else cameraPanel(g, player, mx, my);
                preview(g, player, mx, my);
                timeline(g, player, mx, my);
                if (exportOpen) exportDialog(g, player, mx, my);
                else if (tip != null) tooltip(g, mx, my);
            }
        } finally {
            Vg.clearHole();
            g.pose().popMatrix();
            Vg.exit();
        }
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        for (Picture picture : pictures) {
            g.fill(picture.x(), picture.y(), picture.x() + picture.size(), picture.y() + picture.size(),
                    picture.background());
            if (picture.face() != null) {
                PlayerFaceExtractor.extractRenderState(g, picture.face(), picture.x(), picture.y(), picture.size());
            } else {
                g.item(picture.item(), picture.x(), picture.y());
            }
        }
        g.pose().popMatrix();
    }

    /** Fits the picture, in the window's own shape, between the panels. */
    private void layout() {
        int left = LEFT + GAP * 2;
        int areaW = w - RIGHT - GAP * 2 - left;
        int top = TOP + GAP;
        int areaH = h - TOP - BOTTOM - GAP * 3 - TRANSPORT;
        double aspect = width / (double) height;
        pw = (int) Math.min(areaW, areaH * aspect);
        ph = (int) (pw / aspect);
        px = left + (areaW - pw) / 2;
        py = top + (areaH - ph) / 2;
    }

    // ---- top bar ---------------------------------------------------------------------------------

    private void topBar(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        button(g, GAP, 6, 92, 26, "Leave", false, mx, my, player::exit);
        String name = MenuTheme.fit(font, player.info().name(), w - 420, MenuTheme.FONT_SMALL);
        label(g, name, (w - MenuTheme.width(font, name, MenuTheme.FONT_SMALL)) / 2, 19, DIM);
        button(g, w - 126, 6, 120, 26, "Export video", true, mx, my, () -> {
            player.setPaused(true);
            exportOpen = true;
        });
    }

    // ---- left: players ---------------------------------------------------------------------------

    private void players(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        int x = GAP + 8;
        int y = TOP + GAP;
        int bottom = h - BOTTOM - GAP * 2;
        boolean copying = worldTab && ReplayTools.tool() == ReplayTools.Tool.PLAYER;
        label(g, copying ? "Player to copy" : "Film this player", x, y + 15, INK);
        y += 28;
        List<AbstractClientPlayer> all = player.players();
        Cam cam = player.clip().cam();
        UUID chosen = copying ? ReplayTools.copyOf() : cam.films() && !worldTab ? player.targetId() : null;
        boolean here = chosen == null || all.stream().anyMatch(each -> each.getUUID().equals(chosen));
        if (!here) {
            MenuTheme.fill(g, x, y, LEFT - 16, 38, 7, MenuTheme.alpha(0xFFE0A02B, 40));
            label(g, MenuTheme.fit(font, player.nameOf(chosen), LEFT - 32, MenuTheme.FONT_SMALL), x + 8, y + 12, INK);
            label(g, "Not here at this moment", x + 8, y + 27, DIM);
            y += 42;
        }
        int rows = Math.max(1, (bottom - 6 - y) / 30);
        playerScroll = Math.max(0, Math.min(all.size() - rows, playerScroll));
        for (int i = playerScroll; i < all.size() && i < playerScroll + rows; i++) {
            AbstractClientPlayer each = all.get(i);
            boolean on = each.getUUID().equals(chosen);
            boolean hover = inside(mx, my, x, y, LEFT - 16, 27);
            MenuTheme.fill(g, x, y, LEFT - 16, 27, 7, on ? MenuTheme.accent() : hover ? 0x30FFFFFF : FAINT);
            pictures.add(new Picture(null, each.getSkin(), x + 5, y + 5, 16,
                    on ? MenuTheme.accent() | 0xFF000000 : PANEL));
            label(g, MenuTheme.fit(font, each.getName().getString(), LEFT - 50, MenuTheme.FONT_SMALL), x + 27, y + 14,
                    INK);
            zones.add(new Zone(x, y, LEFT - 16, 27, () -> {
                if (copying) ReplayTools.copyOf(each.getUUID());
                else film(player, each.getUUID());
            }));
            y += 30;
        }
        if (all.isEmpty()) label(g, "Nobody is here at this moment", x, y + 10, DIM);
        if (all.size() > rows) {
            int track = bottom - 6 - (y - rows * 30);
            int bar = Math.max(16, track * rows / all.size());
            int at = y - rows * 30 + (track - bar) * playerScroll / (all.size() - rows);
            MenuTheme.fill(g, GAP + LEFT - 5, at, 3, bar, 1, 0x50FFFFFF);
        }
    }

    /** Points the clip at a player; a camera that is not about anyone becomes one that follows them. */
    private void film(ReplayPlayer player, UUID who) {
        worldTab = false;
        int index = player.clipIndex();
        ReplayProject.Clip clip = player.clip().target(who);
        player.project().set(index, clip.cam().films() ? clip : clip.camera(Cam.FOLLOW));
        player.setFree(null);
        player.saveProject();
    }

    // ---- right: camera ---------------------------------------------------------------------------

    private int tabs(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        int x = w - RIGHT - GAP + 8;
        int y = TOP + GAP + 8;
        button(g, x, y, 96, 26, "Camera", !worldTab, mx, my, () -> {
            worldTab = false;
            player.setFree(null);
        });
        button(g, x + 100, y, 96, 26, "World", worldTab, mx, my, () -> {
            if (!worldTab) player.setFree(player.view());
            worldTab = true;
        });
        return y + 36;
    }

    private void cameraPanel(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        int x = w - RIGHT - GAP + 8;
        int y = tabs(g, player, mx, my);
        ReplayProject project = player.project();
        int index = player.clipIndex();
        ReplayProject.Clip clip = player.clip();
        int column = 0;
        for (Cam cam : Cam.values()) {
            int width = column == 4 ? 196 : 96;
            button(g, x + column % 2 * 100, y + column / 2 * 29, width, 26, cam.label, clip.cam() == cam, true, cam.about,
                    mx, my, () -> camera(player, cam));
            column++;
        }
        y += 94;
        switch (clip.cam()) {
            case FOLLOW, ORBIT -> {
                ReplayProject.Rig rig = clip.rig();
                slider(g, x, y, "Distance", String.format(Locale.ROOT, "%.1f", rig.distance()), rig.distance(), 1, 20,
                        mx, my, value -> rig(player, new ReplayProject.Rig(rig.yaw(), rig.pitch(), (float) value)));
                slider(g, x, y + 27, "Height", Math.round(rig.pitch()) + "\u00b0", rig.pitch(), -45, 88, mx, my,
                        value -> rig(player, new ReplayProject.Rig(rig.yaw(), (float) value, rig.distance())));
                slider(g, x, y + 54, "Side", Math.round(rig.yaw()) + "\u00b0", rig.yaw(), -180, 179.9, mx, my,
                        value -> rig(player, new ReplayProject.Rig((float) value, rig.pitch(), rig.distance())));
                button(g, x, y + 82, 196, 24, "Reset camera", false,
                        !rig.equals(ReplayProject.Rig.DEFAULT), null, mx, my, () -> {
                            project.set(index, player.clip().rig(ReplayProject.Rig.DEFAULT));
                            player.saveProject();
                        });
            }
            case PATH -> {
                button(g, x, y, 196, 28, "Add key here", true, mx, my, player::addKey);
                int keys = player.path().keys().size();
                button(g, x, y + 33, 96, 24, "Remove key", false, keys > 0, null, mx, my, player::removeKey);
                button(g, x + 100, y + 33, 96, 24, player.path().smooth() ? "Curved" : "Straight", false, keys > 1,
                        null, mx, my, () -> {
                            player.path().setSmooth(!player.path().smooth());
                            player.savePath();
                        });
                label(g, keys < 2 ? "Move the view, add a key," : keys + " keys. Move the view, add", x, y + 72, DIM);
                label(g, keys < 2 ? "then do it again further on." : "a key at another moment.", x, y + 86, DIM);
            }
            case SHOT -> {
                label(g, "Drag the picture to aim.", x, y + 8, DIM);
                label(g, "W A S D to move, E up, Q down.", x, y + 24, DIM);
                label(g, "Scroll to go in or out.", x, y + 40, DIM);
            }
            case POV -> label(g, "Choose a player on the left.", x, y + 8, DIM);
        }
        int foot = h - BOTTOM - GAP * 2 - 76;
        label(g, "Speed", x, foot, DIM);
        int at = x;
        for (float speed : ReplayProject.SPEEDS) {
            button(g, at, foot + 9, 31, 24, speed(speed), clip.speed() == speed, mx, my, () -> {
                project.set(index, player.clip().speed(speed));
                player.saveProject();
            });
            at += 33;
        }
        button(g, x, foot + 42, 196, 24, "Use this camera on all clips", false, project.clips().size() > 1, null, mx,
                my, () -> {
                    project.filmAllLike(index);
                    player.saveProject();
                });
    }

    private void camera(ReplayPlayer player, Cam cam) {
        ReplayProject.Clip clip = player.clip();
        CameraPath.Key view = player.view();
        // A still or a path starts from what is on screen, so choosing one never throws the view away.
        if (cam == Cam.SHOT) clip = clip.shot(shot(view));
        player.project().set(player.clipIndex(), clip.camera(cam));
        player.setFree(cam == Cam.PATH && player.path().keys().isEmpty() ? view : null);
        player.saveProject();
    }

    private static ReplayProject.Shot shot(CameraPath.Key view) {
        return new ReplayProject.Shot(view.x(), view.y(), view.z(), view.yaw(), view.pitch(), view.fov());
    }

    private static void rig(ReplayPlayer player, ReplayProject.Rig rig) {
        player.project().adjust(player.clipIndex(), player.clip().rig(rig));
    }

    // ---- right: world ----------------------------------------------------------------------------

    private void worldPanel(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        int x = w - RIGHT - GAP + 8;
        int y = tabs(g, player, mx, my);
        int bottom = h - BOTTOM - GAP * 2;
        int column = 0;
        for (ReplayTools.Tool tool : ReplayTools.Tool.values()) {
            button(g, x + column % 2 * 100, y + column / 2 * 29, 96, 26, tool.label, ReplayTools.tool() == tool, true,
                    tool.about, mx, my, () -> ReplayTools.tool(tool));
            column++;
        }
        y += 64;
        if (ReplayTools.tool() == ReplayTools.Tool.PLACE) {
            field(g, x, y, 196, blockQuery, "Search blocks", 1, mx, my);
            y += 32;
            List<Block> found = blocks();
            int rows = Math.max(1, Math.min(5, (bottom - 66 - y) / 28));
            int last = Math.max(0, (found.size() + 6) / 7 - rows);
            blockScroll = Math.max(0, Math.min(last, blockScroll));
            for (int i = blockScroll * 7; i < found.size() && i < (blockScroll + rows) * 7; i++) {
                Block block = found.get(i);
                int bx = x + i % 7 * 28;
                int by = y + (i / 7 - blockScroll) * 28;
                boolean on = ReplayTools.block().getBlock() == block;
                boolean hover = inside(mx, my, bx, by, 26, 26);
                MenuTheme.fill(g, bx, by, 26, 26, 6, on ? MenuTheme.accent() : hover ? 0x40FFFFFF : FAINT);
                pictures.add(new Picture(new ItemStack(block), null, bx + 5, by + 5, 16,
                        on ? MenuTheme.accent() | 0xFF000000 : PANEL));
                if (hover) tip = block.getName().getString();
                zones.add(new Zone(bx, by, 26, 26, () -> ReplayTools.block(block.defaultBlockState())));
            }
            if (found.isEmpty()) label(g, "No block with that name", x, y + 10, DIM);
        } else if (ReplayTools.tool() == ReplayTools.Tool.PLAYER) {
            label(g, "Choose a player on the left, or", x, y + 4, DIM);
            field(g, x, y + 16, 196, nameQuery, "Type any username", 2, mx, my);
            button(g, x, y + 48, 196, 24, ReplayTools.sneaking() ? "Sneaking" : "Standing", false, mx, my,
                    ReplayTools::toggleSneaking);
            label(g, "Then click the ground.", x, y + 88, DIM);
        } else {
            label(g, ReplayTools.tool() == ReplayTools.Tool.BREAK ? "Click a block, mob or player." : "Drag to look.",
                    x, y + 4, DIM);
            label(g, "W A S D to move, E up, Q down.", x, y + 20, DIM);
            label(g, "Your recording itself stays as it was.", x, y + 36, DIM);
        }
        button(g, x, bottom - 62, 196, 24, ReplayTools.fromHere() ? "Starts at the playhead" : "Applies to the whole replay",
                false, mx, my, ReplayTools::toggleFromHere);
        button(g, x, bottom - 34, 196, 26, "Fly there yourself", false, mx, my, () -> {
            player.setPaused(true);
            player.setFlying(true);
            minecraft.gui.setScreen(null);
        });
    }

    private List<Block> blocks() {
        if (!blockQuery.equals(blocksFor)) {
            blocksFor = blockQuery;
            blockScroll = 0;
            String needle = blockQuery.toLowerCase(Locale.ROOT);
            List<Block> found = new ArrayList<>();
            for (Block block : BuiltInRegistries.BLOCK) {
                if (block.getName().getString().toLowerCase(Locale.ROOT).contains(needle)
                        && !new ItemStack(block).isEmpty()) {
                    found.add(block);
                }
            }
            blocks = found;
        }
        return blocks;
    }

    // ---- middle ----------------------------------------------------------------------------------

    private void preview(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        // What the chosen video shape cuts off is darkened.
        if (shape > 0) {
            double aspect = ASPECTS[shape];
            if (pw / (double) ph > aspect) {
                int side = (int) (pw - ph * aspect) / 2;
                MenuTheme.fill(g, px, py, side, ph, 0, 0xD00B0A11);
                MenuTheme.fill(g, px + pw - side, py, side, ph, 0, 0xD00B0A11);
            } else {
                int side = (int) (ph - pw / aspect) / 2;
                MenuTheme.fill(g, px, py, pw, side, 0, 0xD00B0A11);
                MenuTheme.fill(g, px, py + ph - side, pw, side, 0, 0xD00B0A11);
            }
        }
        boolean over = inside(mx, my, px, py, pw, ph) && !exportOpen;
        String note = null;
        if (player.building()) {
            note = "Loading";
        } else if (player.free() != null && !worldTab) {
            note = "Press \u201cAdd key here\u201d to keep this view";
        } else if (over && drag == Drag.NONE && !worldTab) {
            AbstractClientPlayer under = ReplayTools.playerAt(eye(player), ray(mx, my));
            if (under != null && !(player.clip().cam().films() && under == player.subject())) {
                note = "Click to film " + under.getName().getString();
            }
        }
        if (note != null) {
            int width = MenuTheme.width(font, note, MenuTheme.FONT_SMALL) + 20;
            int x = px + (pw - width) / 2;
            MenuTheme.fill(g, x, py + 8, width, 20, 10, 0xD0101018);
            label(g, note, x + 10, py + 18, INK);
        }
        if (leaveAsked > 0 && System.nanoTime() - leaveAsked < 2_500_000_000L) {
            String ask = "Press Escape again to leave. Your edit is saved.";
            int width = MenuTheme.width(font, ask, MenuTheme.FONT_SMALL) + 20;
            MenuTheme.fill(g, px + (pw - width) / 2, py + ph - 30, width, 20, 10, 0xE0101018);
            label(g, ask, px + (pw - width) / 2 + 10, py + ph - 20, INK);
        }

        ReplayProject project = player.project();
        int y = h - BOTTOM - GAP * 2 - TRANSPORT + 6;
        int left = LEFT + GAP * 2;
        int right = w - RIGHT - GAP * 2;
        int middle = (left + right) / 2;
        double time = shownTime(player);
        label(g, clock(time) + " / " + clock(project.duration()), left + 4, y + 14, INK);
        button(g, middle - 102, y, 32, 28, "|<", false, true, "Previous marked moment", mx, my,
                () -> player.jumpToMarker(-1));
        button(g, middle - 68, y, 32, 28, "<", false, true, "Back one step (,)", mx, my, () -> step(player, -1));
        button(g, middle - 34, y, 68, 28, player.paused() ? "Play" : "Pause", true, true, "Space", mx, my,
                () -> play(player));
        button(g, middle + 36, y, 32, 28, ">", false, true, "Forward one step (.)", mx, my, () -> step(player, 1));
        button(g, middle + 70, y, 32, 28, ">|", false, true, "Next marked moment", mx, my,
                () -> player.jumpToMarker(1));
        button(g, right - 92, y, 92, 28, SHAPES[shape], false, true, "Shape of the video", mx, my,
                () -> shape = (shape + 1) % SHAPES.length);
    }

    private double shownTime(ReplayPlayer player) {
        return dragTime >= 0 && drag == Drag.SCRUB ? dragTime : player.time();
    }

    private void play(ReplayPlayer player) {
        if (!worldTab) player.setFree(null);
        player.setPaused(!player.paused());
    }

    private static Vec3 eye(ReplayPlayer player) {
        CameraPath.Key view = player.view();
        return new Vec3(view.x(), view.y(), view.z());
    }

    /** The direction in the world under a point of the preview. */
    private Vec3 ray(double x, double y) {
        var camera = minecraft.gameRenderer.mainCamera();
        double tan = Math.tan(Math.toRadians(ReplayPlayer.get().view().fov()) / 2);
        double across = ((x - px) / pw * 2 - 1) * tan * pw / ph;
        double up = (1 - (y - py) / ph * 2) * tan;
        Vec3 forward = new Vec3(camera.forwardVector());
        return forward.add(new Vec3(camera.leftVector()).scale(-across)).add(new Vec3(camera.upVector()).scale(up));
    }

    // ---- moving the camera by hand ---------------------------------------------------------------

    /** True when the view itself can be moved, rather than turned around a player. */
    private boolean loose(ReplayPlayer player) {
        return worldTab || player.clip().cam() == Cam.SHOT || player.clip().cam() == Cam.PATH;
    }

    private void view(ReplayPlayer player, CameraPath.Key to) {
        if (!worldTab && player.clip().cam() == Cam.SHOT) {
            player.project().adjust(player.clipIndex(), player.clip().shot(shot(to)));
        } else {
            player.setPaused(player.paused() || !worldTab);
            player.setFree(to);
        }
    }

    private CameraPath.Key held(ReplayPlayer player) {
        ReplayProject.Shot shot = player.clip().shot();
        if (!worldTab && player.clip().cam() == Cam.SHOT && shot != null) {
            return new CameraPath.Key(shot.x(), shot.y(), shot.z(), shot.yaw(), shot.pitch(), shot.fov());
        }
        return player.free() != null ? player.free() : player.view();
    }

    private void turn(ReplayPlayer player, double dx, double dy) {
        // A drag across the whole picture is a little over half a turn.
        double degrees = 200.0 / pw;
        if (loose(player)) {
            CameraPath.Key from = held(player);
            view(player, new CameraPath.Key(from.x(), from.y(), from.z(), (float) (from.yaw() - dx * degrees * 0.5),
                    (float) Math.max(-90, Math.min(90, from.pitch() - dy * degrees * 0.5)), from.fov()));
        } else if (player.clip().cam() != Cam.POV) {
            ReplayProject.Rig rig = player.clip().rig();
            rig(player, new ReplayProject.Rig((float) (rig.yaw() + dx * degrees), (float) (rig.pitch() + dy * degrees),
                    rig.distance()));
        }
    }

    private void fly(ReplayPlayer player, double forward, double left, double up) {
        CameraPath.Key from = held(player);
        Vec3 by = Vec3.directionFromRotation(from.pitch(), from.yaw()).scale(forward)
                .add(Vec3.directionFromRotation(0, from.yaw() - 90).scale(left)).add(0, up, 0);
        view(player, new CameraPath.Key(from.x() + by.x, from.y() + by.y, from.z() + by.z, from.yaw(), from.pitch(),
                from.fov()));
    }

    /** One undo step for a whole movement, however many small steps it is made of. */
    private void beginNudge(ReplayPlayer player) {
        long now = System.nanoTime();
        if (!worldTab && player.clip().cam() != Cam.PATH && now - lastNudge > 700_000_000L) {
            player.project().remember();
        }
        lastNudge = now;
    }

    private void nudge(ReplayPlayer player) {
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - lastFrame) / 1e9);
        lastFrame = now;
        if (typing != 0 || exportOpen || minecraft.hasControlDown() || !loose(player)) return;
        double forward = axis(InputConstants.KEY_W, InputConstants.KEY_S);
        double left = axis(InputConstants.KEY_A, InputConstants.KEY_D);
        double up = axis(InputConstants.KEY_E, InputConstants.KEY_Q);
        if (forward == 0 && left == 0 && up == 0) return;
        beginNudge(player);
        double speed = (minecraft.hasShiftDown() ? 30 : 9) * seconds;
        fly(player, forward * speed, left * speed, up * speed);
    }

    private double axis(int more, int less) {
        return (InputConstants.isKeyDown(minecraft.getWindow(), more) ? 1 : 0)
                - (InputConstants.isKeyDown(minecraft.getWindow(), less) ? 1 : 0);
    }

    // ---- timeline --------------------------------------------------------------------------------

    private int timeX(double time) {
        return 22 + (int) Math.round((time - offset) * pixelsPerTick);
    }

    private double timeAt(double x) {
        return offset + (x - 22) / pixelsPerTick;
    }

    private int track() {
        return h - BOTTOM - GAP + 66;
    }

    private void timeline(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        ReplayProject project = player.project();
        int top = h - BOTTOM - GAP;
        MenuTheme.fill(g, GAP, top, w - GAP * 2, BOTTOM, 10, PANEL);
        double time = shownTime(player);
        boolean trimming = drag == Drag.TRIM_START || drag == Drag.TRIM_END;
        // While an edge is held the scale stands still, or the edge would run away from the pointer.
        if (!trimming) {
            pixelsPerTick = (w - 44) / Math.max(20, project.duration()) * zoom;
            double visible = (w - 44) / pixelsPerTick;
            if (!player.paused() && (time < offset || time > offset + visible)) offset = time;
            offset = Math.max(0, Math.min(Math.max(0, project.duration() - visible), offset));
        }
        int selected = player.clipIndex();
        int clips = project.clips().size();

        int y = top + 8;
        int x = 14;
        button(g, x, y, 52, 26, "Undo", false, project.canUndo(), "Ctrl Z", mx, my, player::undo);
        button(g, x + 56, y, 52, 26, "Redo", false, project.canRedo(), "Ctrl Y", mx, my, player::redo);
        x += 124;
        button(g, x, y, 62, 26, "Split", false, true, "Cut at the playhead (B)", mx, my, () -> split(player));
        button(g, x + 66, y, 62, 26, "Delete", false, clips > 1, "Remove this clip (Del)", mx, my,
                () -> delete(player));
        button(g, x + 132, y, 76, 26, "Duplicate", false, true, "Repeat this clip", mx, my, () -> {
            project.duplicate(selected);
            player.saveProject();
        });
        button(g, w - 126, y, 28, 26, "-", false, zoom > 1, null, mx, my, () -> zoom(1 / 1.6, w / 2.0));
        button(g, w - 94, y, 28, 26, "+", false, zoom < 40, null, mx, my, () -> zoom(1.6, w / 2.0));
        button(g, w - 62, y, 48, 26, "Fit", false, zoom > 1, null, mx, my, () -> zoom = 1);

        int ruler = top + 42;
        double visible = (w - 44) / pixelsPerTick;
        double step = 10;
        while (step * pixelsPerTick < 58) step *= 2;
        for (double t = Math.ceil(offset / step) * step; t <= offset + visible; t += step) {
            int at = timeX(t);
            MenuTheme.fill(g, at, ruler + 12, 1, 5, 0, 0x50FFFFFF);
            if (at < w - 50) label(g, clock(t), at + 4, ruler + 8, DIM);
        }

        int track = track();
        int target = -1;
        double start = 0;
        for (int i = 0; i < clips; i++) {
            ReplayProject.Clip clip = project.clips().get(i);
            int left = Math.max(12, timeX(start));
            int right = Math.min(w - 12, timeX(start + clip.length()));
            double begins = start;
            start += clip.length();
            if (right - left < 2) continue;
            if (drag == Drag.REORDER && moved && mouse >= left && mouse < right) target = i;
            clip(g, player, clip, left, right, track, i == selected, drag == Drag.REORDER && moved && i == dragClip);
            for (ReplayFiles.Marker marker : player.markers()) {
                if (marker.tick() < clip.in() || marker.tick() >= clip.out()) continue;
                int at = timeX(begins + (marker.tick() - clip.in()) / (double) clip.speed());
                if (at < left || at > right) continue;
                MenuTheme.fill(g, at - 2, track + 57, 5, 9, 2, ReplayHud.markerColor(marker.kind()));
                if (inside(mx, my, at - 5, track + 52, 11, 18)) tip = marker.label();
            }
            if (clip.cam() == Cam.PATH) {
                for (int key : player.path().keys().subMap(clip.in(), true, clip.out(), true).keySet()) {
                    int at = timeX(begins + (key - clip.in()) / (double) clip.speed());
                    if (at >= left && at <= right) MenuTheme.fill(g, at - 3, track + 42, 7, 7, 3, INK);
                }
            }
        }
        if (target >= 0 && target != dragClip) {
            double edge = project.startOf(target) + (target > dragClip ? project.clips().get(target).length() : 0);
            MenuTheme.fill(g, timeX(edge) - 2, track - 5, 4, 62, 2, 0xFFFFD34D);
        }
        int head = timeX(time);
        if (head >= 12 && head <= w - 12) {
            MenuTheme.fill(g, head - 1, ruler + 8, 2, 78, 1, INK);
            MenuTheme.fill(g, head - 6, ruler + 1, 12, 12, 6, INK);
        }
    }

    private void clip(GuiGraphicsExtractor g, ReplayPlayer player, ReplayProject.Clip clip, int left, int right, int y,
            boolean chosen, boolean lifted) {
        int width = right - left - 2;
        if (chosen) MenuTheme.fill(g, left - 2, y - 2, width + 4, 54, 9, INK);
        MenuTheme.fill(g, left, y, width, 50, 7, lifted ? 0xFF3A3750 : color(clip.cam()));
        if (width > 50) {
            String who = clip.cam().films() && clip.target() != null ? "  " + player.nameOf(clip.target()) : "";
            label(g, MenuTheme.fit(font, clip.cam().label + who, width - 26, MenuTheme.FONT_SMALL), left + 13, y + 16,
                    INK);
            label(g, MenuTheme.fit(font, clock(clip.length()) + (clip.speed() == 1 ? "" : "  " + speed(clip.speed())),
                    width - 26, MenuTheme.FONT_SMALL), left + 13, y + 34, 0xD0FFFFFF);
        }
        if (chosen && width > 20) {
            MenuTheme.fill(g, left + 3, y + 13, 4, 24, 2, INK);
            MenuTheme.fill(g, left + width - 7, y + 13, 4, 24, 2, INK);
        }
    }

    private void zoom(double by, double around) {
        double at = timeAt(around);
        double before = zoom;
        zoom = Math.max(1, Math.min(40, zoom * by));
        // The moment under the pointer stays under it.
        offset = at - (at - offset) * before / zoom;
    }

    private static void split(ReplayPlayer player) {
        double time = player.time();
        if (!player.project().split(time)) return;
        player.jump(player.project().locate(time).clip(), player.position());
        player.saveProject();
    }

    private static void delete(ReplayPlayer player) {
        int index = player.clipIndex();
        double at = player.project().startOf(index);
        if (!player.project().delete(index)) return;
        player.seekTime(Math.min(at, player.project().duration() - 1));
        player.saveProject();
    }

    private static void step(ReplayPlayer player, int ticks) {
        player.setPaused(true);
        player.seekTime(player.time() + ticks);
    }

    // ---- export ----------------------------------------------------------------------------------

    private void exportDialog(GuiGraphicsExtractor g, ReplayPlayer player, int mx, int my) {
        // The dialog takes every click, so the editor behind it cannot be changed by accident.
        zones.clear();
        sliders.clear();
        pictures.clear();
        Vg.clearHole();
        int x = w / 2 - 190;
        int y = h / 2 - 140;
        MenuTheme.fill(g, 0, 0, w, h, 0, 0xB0000000);
        MenuTheme.fill(g, x, y, 380, 280, 14, 0xFF1A1824);
        MenuTheme.text(g, font, "Export video", x + 20, y + 28, INK, MenuTheme.FONT_HEADING);
        choice(g, x, y + 54, "Shape", SHAPES, shape, mx, my, value -> shape = value);
        choice(g, x, y + 92, "Size", new String[] {"Window", "1080p", "720p"}, size, mx, my, value -> size = value);
        choice(g, x, y + 130, "Frames", new String[] {"30 fps", "60 fps"}, fps, mx, my, value -> fps = value);
        choice(g, x, y + 168, "Quality", new String[] {"Standard", "High"}, quality, mx, my,
                value -> quality = value);
        label(g, clock(player.project().duration()) + " of video, without sound. " + ReplayExporter.encoderName() + ".",
                x + 20, y + 216, DIM);
        button(g, x + 20, y + 232, 110, 32, "Cancel", false, mx, my, () -> exportOpen = false);
        button(g, x + 220, y + 232, 140, 32, "Export", true, mx, my, () -> {
            int[] sizes = {0, 1080, 720};
            worldTab = false;
            exportOpen = !ReplayExporter.start(new ReplayExporter.Settings(ASPECTS[shape], sizes[size],
                    fps == 0 ? 30 : 60, quality == 1));
        });
    }

    private void exporting(GuiGraphicsExtractor g, ReplayExporter export, int mx, int my) {
        int x = w / 2 - 210;
        int y = h - 104;
        MenuTheme.fill(g, x, y, 420, 88, 14, 0xF015131D);
        double speed = export.speed();
        int left = (int) Math.ceil((export.frames() - export.frame()) / Math.max(1, speed));
        label(g, export.finishing() ? "Finishing the file" : "Exporting  " + Math.round(export.progress() * 100) + "%",
                x + 18, y + 20, INK);
        MenuTheme.fill(g, x + 18, y + 34, 384, 8, 4, FAINT);
        MenuTheme.fill(g, x + 18, y + 34, Math.max(8, Math.round(384 * export.progress())), 8, 4, MenuTheme.accent());
        if (!export.finishing() && export.frame() > 10) {
            label(g, (left >= 60 ? left / 60 + " min " + left % 60 : String.valueOf(left)) + " s left, "
                    + Math.round(speed) + " frames a second", x + 18, y + 64, DIM);
        }
        button(g, x + 302, y + 50, 100, 28, "Cancel", false, mx, my, export::cancel);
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

    // ---- input -----------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        ReplayPlayer player = ReplayPlayer.get();
        double x = event.x() / scale;
        double y = event.y() / scale;
        typing = 0;
        pressX = mouse = x;
        pressY = y;
        moved = false;
        pressedButton = event.button();
        if (event.button() == 0) {
            for (Slider each : List.copyOf(sliders)) {
                if (x >= each.x() - 6 && x < each.x() + each.w() + 6 && y >= each.y() && y < each.y() + each.h()) {
                    player.project().remember();
                    slider = each;
                    drag = Drag.SLIDER;
                    each.to(x);
                    return true;
                }
            }
            for (Zone zone : List.copyOf(zones)) {
                if (zone.holds(x, y)) {
                    zone.click().run();
                    return true;
                }
            }
        }
        if (ReplayExporter.current() != null || exportOpen || !player.active()) return true;
        if (inside(x, y, px, py, pw, ph)) {
            drag = Drag.VIEW;
            return true;
        }
        if (event.button() != 0 || y < h - BOTTOM - GAP + 40 || y >= h - GAP) return true;
        ReplayProject project = player.project();
        int track = track();
        if (y >= track && y < track + 50) {
            int index = player.clipIndex();
            double start = project.startOf(index);
            int left = timeX(start);
            int right = timeX(start + player.clip().length());
            // Edges are easy to catch, but never so wide that a short clip has no middle.
            double reach = Math.min(10, (right - left) / 4.0);
            boolean first = x >= left - 5 && x < left + reach;
            if (first || x >= right - reach && x < right + 5) {
                project.remember();
                drag = first ? Drag.TRIM_START : Drag.TRIM_END;
                dragClip = index;
                dragStart = player.clip();
                return true;
            }
            if (project.clips().size() > 1 && timeAt(x) < project.duration()) {
                drag = Drag.REORDER;
                dragClip = project.locate(timeAt(x)).clip();
                return true;
            }
        }
        drag = Drag.SCRUB;
        scrub(player, x);
        return true;
    }

    private void scrub(ReplayPlayer player, double x) {
        if (!worldTab) player.setFree(null);
        dragTime = Math.max(0, Math.min(player.project().duration(), timeAt(x)));
        // Moving forward is cheap and shows at once; going back rebuilds the world, so it waits for release.
        if (dragTime > player.time() && dragTime - player.time() < 100) player.seekTime(dragTime);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        ReplayPlayer player = ReplayPlayer.get();
        if (!player.active()) return true;
        double x = event.x() / scale;
        double y = event.y() / scale;
        boolean first = !moved;
        if (Math.abs(x - pressX) + Math.abs(y - pressY) > 4) moved = true;
        mouse = x;
        switch (drag) {
            case SCRUB -> scrub(player, x);
            case SLIDER -> slider.to(x);
            case VIEW -> {
                if (!moved) return true;
                if (first) {
                    lastNudge = 0;
                    beginNudge(player);
                }
                turn(player, dragX / scale, dragY / scale);
            }
            case TRIM_START, TRIM_END -> {
                int ticks = (int) Math.round((x - pressX) / pixelsPerTick * dragStart.speed());
                player.project().adjust(dragClip, dragStart);
                boolean start = drag == Drag.TRIM_START;
                player.project().trim(dragClip, start, (start ? dragStart.in() : dragStart.out()) + ticks);
            }
            default -> {
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        ReplayPlayer player = ReplayPlayer.get();
        Drag ended = drag;
        drag = Drag.NONE;
        if (player.active()) {
            ReplayProject project = player.project();
            switch (ended) {
                case SCRUB -> {
                    if (dragTime >= 0) player.seekTime(dragTime);
                }
                case TRIM_START, TRIM_END -> {
                    ReplayProject.Clip clip = project.clips().get(dragClip);
                    player.jump(dragClip, ended == Drag.TRIM_START ? clip.in() : clip.out() - 1);
                    player.saveProject();
                }
                case REORDER -> {
                    double time = Math.max(0, Math.min(project.duration() - 0.01, timeAt(mouse)));
                    if (!moved) {
                        if (!worldTab) player.setFree(null);
                        player.seekTime(time);
                    } else {
                        int to = project.locate(time).clip();
                        if (project.reorder(dragClip, to)) {
                            player.jump(to, project.clips().get(to).in());
                            player.saveProject();
                        }
                    }
                }
                case VIEW -> {
                    if (moved) player.saveProject();
                    else clickWorld(player, event.x() / scale, event.y() / scale);
                }
                case SLIDER -> player.saveProject();
                default -> {
                }
            }
        }
        dragTime = -1;
        return true;
    }

    private void clickWorld(ReplayPlayer player, double x, double y) {
        if (worldTab) {
            ReplayTools.Tool tool = pressedButton == 1 ? ReplayTools.Tool.BREAK : ReplayTools.tool();
            ReplayTools.use(eye(player), ray(x, y), tool);
            return;
        }
        AbstractClientPlayer under = ReplayTools.playerAt(eye(player), ray(x, y));
        if (under != null) film(player, under.getUUID());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        ReplayPlayer player = ReplayPlayer.get();
        if (!player.active() || exportOpen || ReplayExporter.current() != null) return true;
        double x = mouseX / scale;
        double y = mouseY / scale;
        if (inside(x, y, px, py, pw, ph)) {
            if (loose(player)) {
                beginNudge(player);
                fly(player, scrollY, 0, 0);
            } else if (player.clip().cam() != Cam.POV) {
                beginNudge(player);
                ReplayProject.Rig rig = player.clip().rig();
                rig(player, new ReplayProject.Rig(rig.yaw(), rig.pitch(),
                        (float) (rig.distance() * Math.pow(0.88, scrollY))));
            }
        } else if (y >= h - BOTTOM - GAP) {
            if (minecraft.hasShiftDown() || scrollX != 0) offset -= (scrollY + scrollX) * 60 / pixelsPerTick;
            else zoom(Math.pow(1.25, scrollY), x);
        } else if (x < LEFT + GAP) {
            playerScroll -= (int) Math.signum(scrollY);
        } else if (x > w - RIGHT - GAP) {
            blockScroll -= (int) Math.signum(scrollY);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        ReplayPlayer player = ReplayPlayer.get();
        if (!player.active()) return super.keyPressed(event);
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (ReplayExporter.current() != null) return true;
            if (typing != 0) typing = 0;
            else if (exportOpen) exportOpen = false;
            else if (leaveAsked > 0 && System.nanoTime() - leaveAsked < 2_500_000_000L) player.exit();
            else leaveAsked = System.nanoTime();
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
        boolean control = (event.modifiers() & (InputConstants.MOD_CONTROL | InputConstants.MOD_SUPER)) != 0;
        boolean shift = (event.modifiers() & InputConstants.MOD_SHIFT) != 0;
        switch (event.key()) {
            case InputConstants.KEY_SPACE -> play(player);
            case InputConstants.KEY_LEFT -> player.seekTime(player.time() - 20);
            case InputConstants.KEY_RIGHT -> player.seekTime(player.time() + 20);
            case InputConstants.KEY_COMMA -> step(player, -1);
            case InputConstants.KEY_PERIOD -> step(player, 1);
            case InputConstants.KEY_B -> split(player);
            case InputConstants.KEY_DELETE, InputConstants.KEY_BACKSPACE -> delete(player);
            case InputConstants.KEY_Z -> {
                if (control && shift) player.redo();
                else if (control) player.undo();
            }
            case InputConstants.KEY_Y -> {
                if (control) player.redo();
            }
            default -> {
                // Nothing else in the editor has a key.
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

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- drawing helpers -------------------------------------------------------------------------

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private void tooltip(GuiGraphicsExtractor g, int mx, int my) {
        int width = MenuTheme.width(font, tip, MenuTheme.FONT_SMALL) + 16;
        int x = Math.max(4, Math.min(w - width - 4, mx - width / 2));
        int y = my > 60 ? my - 28 : my + 18;
        // Item pictures may not show through what lies over them.
        Vg.clearHole();
        pictures.removeIf(p -> p.x() < x + width && p.x() + p.size() > x && p.y() < y + 20 && p.y() + p.size() > y);
        MenuTheme.fill(g, x, y, width, 20, 6, 0xFF2A2738);
        label(g, tip, x + 8, y + 10, INK);
    }

    private void slider(GuiGraphicsExtractor g, int x, int y, String name, String value, double at, double min, double max,
            int mx, int my, DoubleConsumer set) {
        label(g, name, x, y + 11, DIM);
        int left = x + 54;
        int width = 104;
        double part = Math.max(0, Math.min(1, (at - min) / (max - min)));
        boolean hover = inside(mx, my, left - 6, y, width + 12, 22);
        MenuTheme.fill(g, left, y + 9, width, 4, 2, 0x28FFFFFF);
        MenuTheme.fill(g, left, y + 9, Math.max(4, (int) (width * part)), 4, 2, MenuTheme.accent());
        int knob = hover ? 12 : 10;
        MenuTheme.fill(g, left + (int) (width * part) - knob / 2, y + 11 - knob / 2, knob, knob, knob / 2, INK);
        label(g, value, left + width + 9, y + 11, INK);
        sliders.add(new Slider(left, y, width, 22, min, max, set));
    }

    private void field(GuiGraphicsExtractor g, int x, int y, int width, String text, String hint, int which, int mx, int my) {
        MenuTheme.fill(g, x, y, width, 26, 7, typing == which ? 0x38FFFFFF : FAINT);
        label(g, text.isEmpty() && typing != which ? hint : text + (typing == which ? "_" : ""), x + 10, y + 13,
                text.isEmpty() && typing != which ? DIM : INK);
        zones.add(new Zone(x, y, width, 26, () -> typing = which));
    }

    private void label(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        MenuTheme.text(g, font, text, x, y, color, MenuTheme.FONT_SMALL);
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int width, int height, String text, boolean strong, int mx,
            int my, Runnable action) {
        button(g, x, y, width, height, text, strong, true, null, mx, my, action);
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int width, int height, String text, boolean strong,
            boolean enabled, String hint, int mx, int my, Runnable action) {
        boolean hover = inside(mx, my, x, y, width, height);
        MenuTheme.fill(g, x, y, width, height, 7, strong ? MenuTheme.alpha(MenuTheme.accent(), hover ? 255 : 215)
                : hover && enabled ? 0x34FFFFFF : FAINT);
        String shown = MenuTheme.fit(font, text, width - 6, MenuTheme.FONT_SMALL);
        label(g, shown, x + (width - MenuTheme.width(font, shown, MenuTheme.FONT_SMALL)) / 2, y + height / 2,
                enabled ? INK : OFF);
        if (enabled) zones.add(new Zone(x, y, width, height, action));
        if (hover && hint != null) tip = hint;
    }

    private static int color(Cam cam) {
        return switch (cam) {
            case FOLLOW -> 0xFF2F6BDE;
            case ORBIT -> 0xFF7A4FD0;
            case POV -> 0xFF0E8C84;
            case SHOT -> 0xFFB45A1E;
            case PATH -> 0xFFB23A6B;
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
