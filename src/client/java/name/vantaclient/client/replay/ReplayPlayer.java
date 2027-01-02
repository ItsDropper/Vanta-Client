package name.vantaclient.client.replay;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import name.vantaclient.client.gui.VantaNotificationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.telemetry.TelemetryEventSender;
import net.minecraft.client.telemetry.WorldSessionTelemetryManager;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundTickingStatePacket;
import net.minecraft.server.ServerLinks;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Plays a replay by feeding its packets to a client world that no server is behind. The viewer is an
 * ordinary spectator in that world, so free flight, spectating a player and third person are the
 * game's own.
 */
public final class ReplayPlayer {
    /** The viewer's entity id, chosen well away from anything a server hands out. */
    public static final int VIEWER_ID = 0x5EADBEEF;

    private static final ReplayPlayer INSTANCE = new ReplayPlayer();

    public static ReplayPlayer get() {
        return INSTANCE;
    }

    private record Pose(Vec3 position, float yaw, float pitch) {}

    private ReplayFiles.Info info;
    private List<ReplayFiles.Segment> segments = List.of();
    private List<ReplayFiles.Marker> markers = List.of();
    private CameraPath path = new CameraPath();
    private RegistryAccess.Frozen registries;

    private ClientPacketListener listener;
    private EmbeddedChannel channel;
    private ReplayRecorder.PacketCodec codec;

    private int segment;
    private List<ReplayFiles.Frame> frames = List.of();
    private int next;
    private int base;
    private int position;
    private int previous;
    private boolean paused = true;
    private float sentRate = -1;
    private boolean sentFrozen;
    private ReplayProject project;
    private final ReplayScene scene = new ReplayScene();
    private int clip;
    private double owed;
    private boolean flying;
    /** The editor's own view, while the user looks around instead of through the clip's camera. */
    private CameraPath.Key free;
    private final ReplayCamera filming = new ReplayCamera();
    /** Frames left to wait for the terrain after the world was rebuilt. */
    private int building;
    private final Map<UUID, String> names = new java.util.HashMap<>();
    private int exportTarget;
    private java.nio.file.Path lastExport;

    private ReplayPlayer() {}

    public boolean active() {
        return info != null;
    }

    public ReplayFiles.Info info() {
        return info;
    }

    public List<ReplayFiles.Marker> markers() {
        return markers;
    }

    public CameraPath path() {
        return path;
    }

    public ReplayProject project() {
        return project;
    }

    /** Ticks from the start of the recording. */
    public int position() {
        return position;
    }

    public int length() {
        return info == null ? 0 : info.ticks();
    }

    public int clipIndex() {
        return Math.min(clip, project.clips().size() - 1);
    }

    public ReplayProject.Clip clip() {
        return project.clips().get(clipIndex());
    }

    /** Where the playhead is in the finished video, in ticks. */
    public double time() {
        ReplayProject.Clip current = clip();
        double into = (Math.max(current.in(), Math.min(current.out(), position)) - current.in()) / current.speed();
        return project.startOf(clipIndex()) + into;
    }

    public void seekTime(double time) {
        ReplayProject.At at = project.locate(Math.max(0, Math.min(project.duration(), time)));
        jump(at.clip(), (int) Math.round(at.tick()));
    }

    /** Selects a clip and moves to a tick of the recording inside it; true when that was not already showing. */
    public boolean jump(int index, int tick) {
        ReplayProject.Clip before = clip();
        clip = Math.max(0, Math.min(project.clips().size() - 1, index));
        owed = 0;
        if (!clip().sameView(before)) filming.cut();
        if (tick == position) return false;
        seek(tick);
        return true;
    }

    public boolean paused() {
        return paused;
    }

    public void setPaused(boolean value) {
        paused = value;
        if (!value && time() >= project.duration() - 1) jump(0, project.clips().getFirst().in());
    }

    /** True while the user is flying around the scene rather than seeing the clip's own camera. */
    public boolean flying() {
        return flying;
    }

    public void setFlying(boolean value) {
        flying = value;
        if (value) {
            free = null;
            Minecraft.getInstance().setCameraEntity(Minecraft.getInstance().player);
        }
    }

    /** What the camera shows right now, as a view that can be kept or moved. */
    public CameraPath.Key view() {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        Vec3 at = camera.position();
        CameraPath.Key shown = camera(1);
        float fov = shown != null ? shown.fov() : Minecraft.getInstance().options.fov().get();
        return new CameraPath.Key(at.x, at.y, at.z, camera.yRot(), camera.xRot(), fov);
    }

    public CameraPath.Key free() {
        return free;
    }

    /** Shows this view instead of the clip's camera; null goes back to the clip's camera. */
    public void setFree(CameraPath.Key value) {
        free = value;
        if (value == null) filming.cut();
    }

    /** True while the world behind a jump is still being put together. */
    public boolean building() {
        return building > 0;
    }

    /** Called once per drawn frame, before the interface. */
    public void frameDrawn(com.mojang.blaze3d.pipeline.RenderTarget target) {
        if (!active()) return;
        if (building > 0) {
            building--;
            // The first frames still count the old world's terrain.
            if (building < 117 && Minecraft.getInstance().levelRenderer.hasRenderedAllSections()) building = 0;
        }
        // Until then the preview keeps its last picture rather than flashing an empty sky.
        if (building == 0 && ReplayExporter.current() == null) ReplayFrames.copyToPreview(target);
    }

    public java.nio.file.Path lastExport() {
        return lastExport;
    }

    void exported(java.nio.file.Path file) {
        lastExport = file;
    }

    void prepareExport() {
        lastExport = null;
        flying = false;
        free = null;
        paused = true;
        filming.cut();
        jump(0, project.clips().getFirst().in());
        exportTarget = position;
    }

    void exportTo(int tick) {
        exportTarget = tick;
        // Between ticks the camera and entities are blended from the tick before.
        previous = Math.max(0, tick - 1);
    }

    void finishExport() {
        paused = true;
    }

    /** Keeps the current view as a camera key at the playhead. */
    public void addKey() {
        path.keys().put(position, view());
        savePath();
        setFree(null);
    }

    public void removeKey() {
        var nearest = path.keys().floorKey(position);
        if (nearest == null) nearest = path.keys().ceilingKey(position);
        if (nearest != null) path.keys().remove(nearest);
        savePath();
    }

    public void savePath() {
        try {
            path.save(info.folder());
        } catch (IOException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not save the camera path");
        }
    }

    public void saveProject() {
        try {
            project.save(info.folder());
        } catch (IOException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not save the edit");
        }
    }

    /** After a change to the scene: show it and keep it. */
    public void changed() {
        saveProject();
        scene.apply(project, position, listener);
    }

    public void undo() {
        List<ReplayProject.Change> before = List.copyOf(project.changes());
        if (project.undo()) restored(before);
    }

    public void redo() {
        List<ReplayProject.Change> before = List.copyOf(project.changes());
        if (project.redo()) restored(before);
    }

    private void restored(List<ReplayProject.Change> before) {
        clip = clipIndex();
        // Only a change to the world itself needs the world built again.
        if (!before.equals(project.changes())) rebuild();
        ReplayProject.Clip now = clip();
        if (position < now.in() || position > now.out()) seek(Math.max(now.in(), Math.min(now.out(), position)));
        filming.cut();
        saveProject();
    }

    /** Builds the world again, so a change that was taken back is really gone. */
    private void rebuild() {
        int at = position;
        try {
            restart(segmentAt(at), viewerPose());
            advance(at);
            previous = position;
            settle();
            scene.apply(project, position, listener);
        } catch (IOException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not read: " + failure.getMessage());
        }
    }

    /**
     * Puts everything where the recording says it is now. The game glides entities to new places over a
     * few ticks, which after a jump would leave them, and the camera on them, somewhere else.
     */
    private void settle() {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (var entity : level.entitiesForRendering()) {
            if (entity.getId() == VIEWER_ID) continue;
            var gliding = entity.getInterpolation();
            if (gliding != null && gliding.hasActiveInterpolation()) {
                var target = gliding.target();
                Vec3 to = target.position();
                float yaw = target.yRot();
                float pitch = target.xRot();
                gliding.cancel();
                entity.snapTo(to.x, to.y, to.z, yaw, pitch);
            }
            entity.setOldPosAndRot();
            if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
                var head = (name.vantaclient.mixin.LivingHeadAccessor) living;
                if (head.vanta$headSteps() > 0) {
                    living.setYHeadRot((float) head.vanta$headTarget());
                    head.vanta$setHeadSteps(0);
                }
                living.yHeadRotO = living.getYHeadRot();
            }
        }
        filming.cut();
    }

    private int segmentAt(int tick) {
        int wanted = 0;
        for (int i = 0; i < segments.size(); i++) {
            if (segments.get(i).startTick() - base <= tick) wanted = i;
        }
        return wanted;
    }

    /** Jumps to the next marker after the playhead, or the previous one with a negative direction. */
    public void jumpToMarker(int direction) {
        Integer found = null;
        for (ReplayFiles.Marker marker : markers) {
            // Land shortly before the moment, so it can be watched happening.
            int at = Math.max(0, marker.tick() - 40);
            if (direction > 0 && at > position && (found == null || at < found)) found = at;
            if (direction < 0 && at < position - 20 && (found == null || at > found)) found = at;
        }
        if (found == null) return;
        for (int i = 0; i < project.clips().size(); i++) {
            ReplayProject.Clip each = project.clips().get(i);
            if (found >= each.in() && found < each.out()) {
                jump(i, found);
                return;
            }
        }
        seek(found);
    }

    public void open(ReplayFiles.Info replay) {
        Minecraft client = Minecraft.getInstance();
        if (active()) return;
        try {
            List<ReplayFiles.Segment> parts = ReplayFiles.segments(replay.folder());
            if (parts.isEmpty()) throw new IOException("This replay has no data");
            if (!replay.version().equals(net.minecraft.SharedConstants.getCurrentVersion().name())) {
                throw new IOException("Recorded on " + replay.version() + "; open it with that version");
            }
            if (client.level != null) {
                // Stay on the server: the live world is set aside, not left.
                if (!ReplayHold.enter()) return;
                ReplayRecorder.get().stop();
            }
            registries = ReplayRegistries.load(replay.folder().resolve("registries.bin"));
            segments = parts;
            info = replay;
            markers = ReplayFiles.readMarkers(replay.folder());
            path = CameraPath.load(replay.folder());
            codec = new ReplayRecorder.PacketCodec(registries);
            base = parts.getFirst().startTick();
            project = ReplayProject.load(replay.folder(), replay.ticks(), replay.start());
            paused = true;
            flying = false;
            free = null;
            filming.forget();
            names.clear();
            clip = 0;
            owed = 0;
            position = previous = 0;
            restart(0, null);
            seek(project.clips().getFirst().in());
            if (client.level != null && client.gui.screen() == null) {
                client.gui.setScreen(new name.vantaclient.client.gui.ReplayStudioScreen());
            }
        } catch (IOException | RuntimeException failure) {
            failure.printStackTrace();
            VantaNotificationManager.error("Vanta Replay", "Could not open: " + failure.getMessage());
            close();
            ReplayHold.resume();
        }
    }

    private Pose viewerPose() {
        var player = Minecraft.getInstance().player;
        return player == null || listener == null ? null : new Pose(player.position(), player.getYRot(), player.getXRot());
    }

    /** Builds a fresh world from the snapshot at the start of one segment. */
    private void restart(int to, Pose keep) throws IOException {
        Minecraft client = Minecraft.getInstance();
        Screen open = client.gui.screen();
        if (listener != null) {
            client.clearClientLevel(new GenericMessageScreen(Component.literal("Loading")));
            channel.close();
            listener = null;
        }
        Connection connection = new Connection(PacketFlow.CLIENTBOUND);
        channel = new EmbeddedChannel(connection);
        CommonListenerCookie cookie = new CommonListenerCookie(new LevelLoadTracker(),
                new GameProfile(UUID.randomUUID(), "Camera"),
                new WorldSessionTelemetryManager(TelemetryEventSender.DISABLED, false, null, null,
                        java.util.UUID.randomUUID()), registries,
                FeatureFlags.REGISTRY.allFlags(), "Vanta Replay", null, null, Map.of(), null, Map.of(),
                ServerLinks.EMPTY, Map.of(), false,
                net.minecraft.commands.SuggestionBox.EMPTY);
        listener = new ClientPacketListener(client, connection, cookie);
        segment = to;
        frames = ReplayFiles.readSegment(segments.get(to).file());
        next = 0;
        position = previous = segments.get(to).startTick() - base;
        sentRate = -1;
        scene.reset();
        building = 120;
        while (next < frames.size() && frames.get(next).snapshot()) apply(frames.get(next++));

        Abilities abilities = new Abilities();
        abilities.mayfly = true;
        abilities.flying = true;
        abilities.invulnerable = true;
        handle(new ClientboundPlayerAbilitiesPacket(abilities));
        if (client.player != null) {
            if (keep != null) {
                place(keep.position(), keep.yaw(), keep.pitch());
            } else {
                Vec3 back = Vec3.directionFromRotation(0, client.player.getYRot()).scale(-4);
                place(client.player.position().add(back.x, 1.5, back.z), client.player.getYRot(), 12);
            }
        }
        // Rebuilding the world swaps screens; the timeline stays where it was.
        if (open instanceof name.vantaclient.client.gui.ReplayStudioScreen) client.gui.setScreen(open);
    }

    private static void place(Vec3 at, float yaw, float pitch) {
        var player = Minecraft.getInstance().player;
        player.snapTo(at.x, at.y, at.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private void apply(ReplayFiles.Frame frame) {
        try {
            handle(codec.decode(frame.data()));
        } catch (RuntimeException failure) {
            System.err.println("[Vanta Replay] Skipped a recorded packet: " + failure);
        }
    }

    @SuppressWarnings("unchecked")
    private void handle(Packet<? super ClientGamePacketListener> packet) {
        ((Packet<ClientGamePacketListener>) packet).handle(listener);
    }

    /** Applies everything recorded up to {@code to}, crossing segments as needed. */
    private void advance(int to) throws IOException {
        int target = to + base;
        while (true) {
            while (next < frames.size() && frames.get(next).tick() <= target) {
                ReplayFiles.Frame frame = frames.get(next++);
                if (!frame.snapshot()) apply(frame);
            }
            if (next < frames.size() || segment + 1 >= segments.size()
                    || segments.get(segment + 1).startTick() > target) break;
            if (segments.get(segment + 1).newWorld()) {
                restart(segment + 1, viewerPose());
            } else {
                segment++;
                frames = ReplayFiles.readSegment(segments.get(segment).file());
                next = 0;
            }
        }
        position = to;
    }

    public void seek(int to) {
        if (!active()) return;
        int target = Math.max(0, Math.min(length(), to));
        int wanted = segmentAt(target);
        try {
            if (target < position || wanted > segment + 1) restart(wanted, viewerPose());
            advance(target);
            previous = position;
            settle();
            scene.apply(project, position, listener);
        } catch (IOException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not read: " + failure.getMessage());
        }
    }

    public void tick(Minecraft client) {
        if (!active()) return;
        if (ReplayHold.mustReturn()) {
            exit();
            return;
        }
        boolean loading = client.gui.screen() instanceof LevelLoadingScreen || client.gui.screen() instanceof GenericMessageScreen;
        if (client.level == null) {
            // Left through some other menu.
            if (!loading) exit();
            return;
        }
        if (listener == null) return;
        channel.releaseOutbound();
        listener.tick();
        if (client.gui.screen() instanceof LevelLoadingScreen) return;
        // Escape opens the editor: a pause menu here would offer to disconnect.
        boolean exporting = ReplayExporter.current() != null;
        if (client.gui.screen() instanceof net.minecraft.client.gui.screens.PauseScreen
                || client.gui.screen() == null && (!flying || exporting)) {
            if (flying) setFree(view());
            flying = false;
            client.gui.setScreen(new name.vantaclient.client.gui.ReplayStudioScreen());
        }
        float speed = clip().speed();
        float rate = exporting ? 20 : 20 * Math.min(1, speed);
        boolean frozen = !exporting && paused;
        if (rate != sentRate || frozen != sentFrozen) {
            sentRate = rate;
            sentFrozen = frozen;
            handle(new ClientboundTickingStatePacket(rate, frozen));
        }
        try {
            if (exporting) {
                if (position < exportTarget) {
                    previous = position;
                    advance(position + 1);
                }
            } else {
                previous = position;
                if (!paused) {
                    // Slow motion slows the game's clock, so it is still one recorded tick per game tick.
                    owed += Math.max(1, speed);
                    int step = (int) owed;
                    owed -= step;
                    advance(Math.min(Math.min(length(), clip().out()), position + step));
                    if (position >= Math.min(length(), clip().out())) nextClip();
                }
            }
        } catch (IOException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not read: " + failure.getMessage());
            paused = true;
        }
        if (client.level == null || client.player == null) return;
        scene.apply(project, position, listener);
        film(client);
    }

    private void nextClip() {
        if (clipIndex() + 1 >= project.clips().size()) {
            paused = true;
        } else {
            jump(clipIndex() + 1, project.clips().get(clipIndex() + 1).in());
        }
    }

    /** Keeps the viewer with the clip's camera, so the right terrain and sounds are around it. */
    private void film(Minecraft client) {
        AbstractClientPlayer through = null;
        if (!flying && free == null && clip().cam() == ReplayProject.Cam.POV) through = subject();
        var wanted = through != null ? through : client.player;
        if (client.getCameraEntity() != wanted) client.setCameraEntity(wanted);
        if (through != null) {
            place(through.position(), through.getYRot(), through.getXRot());
            return;
        }
        ReplayProject.Clip current = clip();
        if (current.cam() == ReplayProject.Cam.FOLLOW || current.cam() == ReplayProject.Cam.ORBIT) {
            filming.tick(subject(), current, position);
        }
        CameraPath.Key key = camera(1);
        if (key != null) {
            place(new Vec3(key.x(), key.y() - client.player.getEyeHeight(), key.z()), key.yaw(), key.pitch());
        }
    }

    /** The player the current clip films, or null while they are not in the world. */
    public AbstractClientPlayer subject() {
        List<AbstractClientPlayer> all = players();
        UUID chosen = targetId();
        for (AbstractClientPlayer p : all) {
            if (p.getUUID().equals(chosen)) return p;
        }
        return null;
    }

    /** Who the current clip films: the chosen player, or until one is chosen whoever recorded this. */
    public UUID targetId() {
        if (clip().target() != null) return clip().target();
        List<AbstractClientPlayer> all = players();
        UUID own = Minecraft.getInstance().getUser().getProfileId();
        for (AbstractClientPlayer p : all) {
            if (p.getUUID().equals(own)) return own;
        }
        return all.isEmpty() ? null : all.getFirst().getUUID();
    }

    /** The name of anyone seen so far in this replay. */
    public String nameOf(UUID id) {
        return names.getOrDefault(id, "This player");
    }

    /** The camera for the frame being drawn, or null to leave the viewer's own. */
    public CameraPath.Key camera(float partial) {
        if (!active() || flying || listener == null) return null;
        if (free != null) return free;
        ReplayProject.Clip current = clip();
        double tick = previous + (position - previous) * partial;
        return switch (current.cam()) {
            case SHOT -> {
                var shot = current.shot();
                yield shot == null ? null : new CameraPath.Key(shot.x(), shot.y(), shot.z(), shot.yaw(),
                        shot.pitch(), shot.fov());
            }
            case PATH -> path.sample(tick);
            case FOLLOW, ORBIT -> filming.frame(subject(), current, tick, partial,
                    Minecraft.getInstance().options.fov().get());
            case POV -> null;
        };
    }

    public List<AbstractClientPlayer> players() {
        var level = Minecraft.getInstance().level;
        if (level == null) return List.of();
        List<AbstractClientPlayer> found = new ArrayList<>(level.players());
        found.removeIf(p -> p.getId() == VIEWER_ID || scene.isActor(p));
        for (AbstractClientPlayer p : found) names.put(p.getUUID(), p.getName().getString());
        found.sort((a, b) -> a.getName().getString().compareToIgnoreCase(b.getName().getString()));
        return found;
    }

    /** Leaves the replay, back to the server it was opened from or to the title screen. */
    public void exit() {
        Minecraft client = Minecraft.getInstance();
        if (!active()) return;
        if (ReplayExporter.current() != null) ReplayExporter.current().cancel();
        saveProject();
        if (ReplayHold.active()) {
            close();
            ReplayHold.resume();
        } else {
            if (client.level != null) client.disconnect(new TitleScreen(), false);
            close();
        }
    }

    private void close() {
        if (channel != null) channel.close();
        info = null;
        listener = null;
        channel = null;
        frames = List.of();
        segments = List.of();
        project = null;
        scene.reset();
        ReplayFrames.releasePreview();
    }
}
