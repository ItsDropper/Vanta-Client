package name.vantaclient.client.gui;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.ReplayFeature;
import name.vantaclient.client.gui.menu.MenuTheme;
import name.vantaclient.client.replay.ReplayFiles;
import name.vantaclient.client.replay.ReplayHud;
import name.vantaclient.client.replay.ReplayPlayer;
import name.vantaclient.client.replay.ReplayRecorder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Every saved recording and clip, with the recording controls beside them. */
public final class ReplayLibraryScreen extends VantaToolScreen {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)
            .withZone(ZoneId.systemDefault());
    private static final int ROWS = 6;
    private static final String[] SORTS = {"Newest", "Longest", "Name"};

    private List<ReplayFiles.Info> replays = List.of();
    private final Map<Path, List<ReplayFiles.Marker>> markers = new HashMap<>();
    private String query = "";
    private int sort;
    private int first;
    private Path deleting;
    private long refreshed;

    public ReplayLibraryScreen(Screen parent) {
        super(parent, "Vanta Replay");
    }

    private void refresh() {
        refreshed = System.currentTimeMillis();
        Path active = ReplayRecorder.get().activeFolder();
        List<ReplayFiles.Info> found = new ArrayList<>();
        for (ReplayFiles.Info info : ReplayFiles.list(ReplayRecorder.root())) {
            if (info.folder().equals(active)) continue;
            if (!info.complete()) {
                try {
                    info = ReplayFiles.recover(info);
                } catch (IOException ignored) {
                    continue;
                }
            }
            found.add(info);
            markers.computeIfAbsent(info.folder(), ReplayFiles::readMarkers);
        }
        replays = found;
    }

    private List<ReplayFiles.Info> shown() {
        String needle = query.toLowerCase(Locale.ROOT);
        Comparator<ReplayFiles.Info> order = switch (sort) {
            case 1 -> Comparator.comparingInt((ReplayFiles.Info i) -> i.ticks()).reversed();
            case 2 -> Comparator.comparing(ReplayFiles.Info::name, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparingLong(ReplayFiles.Info::created).reversed();
        };
        return replays.stream()
                .filter(i -> (i.name() + " " + i.server()).toLowerCase(Locale.ROOT).contains(needle))
                .sorted(Comparator.comparing(ReplayFiles.Info::favorite).reversed().thenComparing(order))
                .toList();
    }

    @Override
    protected void drawWindow(GuiGraphics g, int mouseX, int mouseY) {
        // Saving happens on another thread, so the list is read again now and then.
        if (System.currentTimeMillis() - refreshed > 1000) refresh();
        title(g, "Replays", "Type to search. Nothing here is changed by watching it.", mouseX, mouseY);
        List<ReplayFiles.Info> list = shown();
        first = Math.max(0, Math.min(first, list.size() - ROWS));

        MenuTheme.fill(g, 18, 70, 400, 32, 10, MenuTheme.alpha(MenuTheme.wash(), 18));
        MenuTheme.text(g, font, query.isEmpty() ? "Search" : query, 32, 86,
                query.isEmpty() ? MenuTheme.textDim() : MenuTheme.ink(), MenuTheme.FONT_UI);
        button(g, 428, 70, 120, 32, SORTS[sort], false, mouseX, mouseY, () -> sort = (sort + 1) % SORTS.length);

        if (list.isEmpty()) {
            MenuTheme.text(g, font, query.isEmpty() ? "No replays yet. Record a session or save a clip."
                    : "Nothing matches that search.", 32, 140, MenuTheme.textDim(), MenuTheme.FONT_UI);
        }
        long total = 0;
        for (ReplayFiles.Info info : replays) total += info.bytes();
        for (int row = 0; row < ROWS && first + row < list.size(); row++) {
            row(g, list.get(first + row), 18, 112 + row * 72, mouseX, mouseY);
        }
        MenuTheme.text(g, font, replays.size() + " saved, " + size(total)
                        + (list.size() > ROWS ? "   Scroll for more" : ""), 18, 558,
                MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        controls(g, 636, 70, mouseX, mouseY);
    }

    private void row(GuiGraphics g, ReplayFiles.Info info, int x, int y, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + 600 && mouseY >= y && mouseY < y + 64;
        MenuTheme.fill(g, x, y, 600, 64, 12, MenuTheme.alpha(MenuTheme.wash(), hover ? 30 : 16));
        MenuTheme.text(g, font, MenuTheme.fit(font, info.name(), 350, MenuTheme.FONT_MEDIUM), x + 14, y + 16,
                MenuTheme.ink(), MenuTheme.FONT_MEDIUM);
        String meta = ReplayHud.time(info.ticks() - info.start()) + "   " + DATE.format(Instant.ofEpochMilli(info.created()))
                + "   " + info.version() + "   " + size(info.bytes());
        MenuTheme.text(g, font, MenuTheme.fit(font, meta, 350, MenuTheme.FONT_SMALL), x + 14, y + 33,
                MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        // The recording as a strip, with its marked moments where they happened.
        MenuTheme.fill(g, x + 14, y + 49, 350, 5, 2, MenuTheme.alpha(MenuTheme.wash(), 36));
        for (ReplayFiles.Marker marker : markers.getOrDefault(info.folder(), List.of())) {
            int at = Math.round(346 * Math.min(1.0f, marker.tick() / (float) Math.max(1, info.ticks())));
            MenuTheme.fill(g, x + 14 + at, y + 47, 4, 9, 2, ReplayHud.markerColor(marker.kind()));
        }
        boolean inWorld = minecraft.level != null;
        button(g, x + 374, y + 15, 86, 34, inWorld ? "Leave, play" : "Play", true, mouseX, mouseY,
                () -> ReplayPlayer.get().open(info));
        button(g, x + 466, y + 15, 58, 34, info.favorite() ? "Unpin" : "Pin", false, mouseX, mouseY,
                () -> pin(info));
        boolean sure = info.folder().equals(deleting);
        button(g, x + 530, y + 15, 62, 34, sure ? "Sure?" : "Delete", false, mouseX, mouseY, () -> {
            if (!sure) {
                deleting = info.folder();
                return;
            }
            try {
                ReplayFiles.delete(info.folder());
            } catch (IOException failure) {
                VantaNotificationManager.error("Vanta Replay", "Could not delete it");
            }
            deleting = null;
            refreshed = 0;
        });
    }

    private void pin(ReplayFiles.Info info) {
        try {
            ReplayFiles.writeInfo(new ReplayFiles.Info(info.folder(), info.name(), info.created(), info.ticks(),
                    info.start(), info.version(), info.server(), !info.favorite(), info.complete(), info.bytes()));
        } catch (IOException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not save that");
        }
        refreshed = 0;
    }

    private void controls(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        ReplayRecorder recorder = ReplayRecorder.get();
        boolean on = ReplayFeature.INSTANCE.isEnabled();
        MenuTheme.fill(g, x, y, 246, 486, 14, MenuTheme.alpha(MenuTheme.wash(), 14));
        toggle(g, x + 16, y + 16, 214, "Replay", on, () -> ReplayFeature.INSTANCE.setEnabled(!on));
        toggle(g, x + 16, y + 52, 214, "Record on join", config.replayAutoRecord, () -> {
            config.replayAutoRecord = !config.replayAutoRecord;
            DropperUtilsConfig.save();
        });
        slider(g, x + 16, y + 92, 214, "Instant replay length", config.replayBufferSeconds, 0, 300, " s",
                value -> config.replayBufferSeconds = value / 5 * 5);
        if (on && minecraft.level != null) {
            boolean recording = recorder.recording();
            button(g, x + 16, y + 152, 214, 40,
                    recording ? "Stop  " + ReplayHud.time(recorder.recordedTicks()) : "Start recording", !recording,
                    mouseX, mouseY, () -> {
                        if (recording) recorder.stopSession();
                        else recorder.startSession();
                        refreshed = 0;
                    });
            button(g, x + 16, y + 200, 214, 36, "Save the last " + config.replayBufferSeconds + " s", false,
                    mouseX, mouseY, () -> recorder.saveClip(config.replayBufferSeconds));
        } else {
            MenuTheme.text(g, font, on ? "Join a world to record." : "Turn Replay on to record.", x + 16, y + 172,
                    MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }
        String[][] keys = {{"F7", "Record"}, {"F8", "Save clip"}, {"F9", "Marker"}, {"F10", "Library, timeline"}};
        for (int i = 0; i < keys.length; i++) {
            int ky = y + 270 + i * 30;
            MenuTheme.fill(g, x + 16, ky, 40, 22, 6, MenuTheme.alpha(MenuTheme.wash(), 34));
            MenuTheme.text(g, font, keys[i][0], x + 25, ky + 11, MenuTheme.ink(), MenuTheme.FONT_SMALL);
            MenuTheme.text(g, font, keys[i][1], x + 66, ky + 11, MenuTheme.textDim(), MenuTheme.FONT_SMALL);
        }
    }

    private static String size(long bytes) {
        return bytes < 1024 * 1024 ? Math.max(1, bytes / 1024) + " KB"
                : String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0);
    }

    @Override
    protected void commit() {
        DropperUtilsConfig.save();
    }

    @Override
    protected boolean type(String typed, boolean erase) {
        if (!erase && query.length() < 32) query += typed;
        else if (erase && !query.isEmpty()) query = query.substring(0, query.length() - 1);
        return true;
    }

    @Override
    protected boolean scroll(int mouseX, int mouseY, double amount) {
        first -= (int) Math.signum(amount);
        return true;
    }
}
