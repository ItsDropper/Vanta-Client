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
    public static final float[] SPEEDS = {0.1f, 0.25f, 0.5f, 1, 2, 4, 8};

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
    private boolean paused;
    private int speed = 3;
    private boolean followPath;
    private UUID following;
    private float sentRate = -1;
    private boolean sentFrozen;
    private Integer pendingStart;
    private int loopFrom = -1;
    private int loopTo = -1;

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

    /** Ticks from the start of the replay. */
    public int position() {
        return position;
    }

    public int length() {
        return info == null ? 0 : info.ticks();
    }

    public boolean paused() {
        return paused;
    }

    public void setPaused(boolean value) {
        paused = value;
        if (!value && position >= length()) seek(0);
    }

    public float speed() {
        return SPEEDS[speed];
    }

    public void changeSpeed(int step) {
        speed = Math.max(0, Math.min(SPEEDS.length - 1, speed + step));
    }

    public boolean followingPath() {
        return followPath;
    }

    public void setFollowingPath(boolean value) {
        followPath = value && !path.keys().isEmpty();
        if (followPath) view(null);
    }

    /** Ticks of the loop's start, or -1. */
    public int loopFrom() {
        return loopFrom;
    }

    /** Ticks of the loop's end, or -1 while only the start is set. */
    public int loopTo() {
        return loopTo;
    }

    /** First press marks the start, the second the end, the third turns looping off. */
    public void cycleLoop() {
        if (loopFrom < 0) {
            loopFrom = position;
        } else if (loopTo < 0 && position > loopFrom) {
            loopTo = position;
        } else {
            loopFrom = loopTo = -1;
        }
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
        if (found != null) seek(found);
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
                ReplayRecorder.get().stop();
                client.level.disconnect(Component.literal("Vanta Replay"));
                client.disconnect(new GenericMessageScreen(Component.literal("Opening replay")), false);
            }
            registries = ReplayRegistries.load(replay.folder().resolve("registries.bin"));
            segments = parts;
            info = replay;
            markers = ReplayFiles.readMarkers(replay.folder());
            path = CameraPath.load(replay.folder());
            codec = new ReplayRecorder.PacketCodec(registries);
            base = parts.getFirst().startTick();
            paused = false;
            speed = 3;
            followPath = false;
            following = null;
            loopFrom = loopTo = -1;
            position = previous = 0;
            restart(0, null);
            pendingStart = replay.start() > 0 ? replay.start() : null;
        } catch (IOException | RuntimeException failure) {
            failure.printStackTrace();
            VantaNotificationManager.error("Vanta Replay", "Could not open: " + failure.getMessage());
            close();
        }
    }

    private Pose viewerPose() {
        var player = Minecraft.getInstance().player;
        return player == null || listener == null ? null : new Pose(player.position(), player.getYRot(), player.getXRot());
    }

    /** Builds a fresh world from the snapshot at the start of one segment. */
    private void restart(int to, Pose keep) throws IOException {
        Minecraft client = Minecraft.getInstance();
        Screen open = client.screen;
        if (listener != null) {
            client.clearClientLevel(new GenericMessageScreen(Component.literal("Loading")));
            channel.close();
            listener = null;
        }
        Connection connection = new Connection(PacketFlow.CLIENTBOUND);
        channel = new EmbeddedChannel(connection);
        CommonListenerCookie cookie = new CommonListenerCookie(new LevelLoadTracker(),
                new GameProfile(UUID.randomUUID(), "Camera"),
                new WorldSessionTelemetryManager(TelemetryEventSender.DISABLED, false, null, null), registries,
                FeatureFlags.REGISTRY.allFlags(), "Vanta Replay", null, null, Map.of(), null, Map.of(),
                ServerLinks.EMPTY, Map.of(), false);
        listener = new ClientPacketListener(client, connection, cookie);
        segment = to;
        frames = ReplayFiles.readSegment(segments.get(to).file());
        next = 0;
        position = previous = segments.get(to).startTick() - base;
        sentRate = -1;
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
        if (open instanceof name.vantaclient.client.gui.ReplayStudioScreen) client.setScreen(open);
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
        int wanted = 0;
        for (int i = 0; i < segments.size(); i++) {
            if (segments.get(i).startTick() - base <= target) wanted = i;
        }
        try {
            if (target < position || wanted > segment + 1) restart(wanted, viewerPose());
            advance(target);
            previous = position;
            view(player(following));
        } catch (IOException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not read: " + failure.getMessage());
        }
    }

    public void tick(Minecraft client) {
        if (!active()) return;
        boolean loading = client.screen instanceof LevelLoadingScreen || client.screen instanceof GenericMessageScreen;
        if (client.level == null) {
            // Left through the pause menu.
            if (!loading) close();
            return;
        }
        if (listener == null) return;
        channel.releaseOutbound();
        listener.tick();
        if (client.screen instanceof LevelLoadingScreen) return;
        if (pendingStart != null) {
            seek(pendingStart);
            pendingStart = null;
        }
        float rate = 20 * Math.min(1, speed());
        if (rate != sentRate || paused != sentFrozen) {
            sentRate = rate;
            sentFrozen = paused;
            handle(new ClientboundTickingStatePacket(rate, paused));
        }
        previous = position;
        if (!paused) {
            try {
                advance(Math.min(length(), position + Math.max(1, (int) speed())));
            } catch (IOException failure) {
                VantaNotificationManager.error("Vanta Replay", "Could not read: " + failure.getMessage());
                paused = true;
            }
            if (loopTo > loopFrom && position >= loopTo) seek(loopFrom);
            else if (position >= length()) paused = true;
        }
        if (following != null && !(client.getCameraEntity() instanceof AbstractClientPlayer shown
                && shown.getUUID().equals(following))) {
            AbstractClientPlayer again = player(following);
            if (again != null) client.setCameraEntity(again);
        }
        if (followPath) {
            CameraPath.Key key = path.sample(position);
            if (key != null) place(new Vec3(key.x(), key.y() - client.player.getEyeHeight(), key.z()),
                    key.yaw(), key.pitch());
        }
    }

    /** The camera path's pose for the frame being drawn, or null when the camera is free. */
    public CameraPath.Key camera(float partial) {
        return active() && followPath ? path.sample(previous + (position - previous) * partial) : null;
    }

    public List<AbstractClientPlayer> players() {
        var level = Minecraft.getInstance().level;
        if (level == null) return List.of();
        List<AbstractClientPlayer> found = new ArrayList<>(level.players());
        found.removeIf(p -> p.getId() == VIEWER_ID);
        found.sort((a, b) -> a.getName().getString().compareToIgnoreCase(b.getName().getString()));
        return found;
    }

    private AbstractClientPlayer player(UUID id) {
        if (id == null) return null;
        for (AbstractClientPlayer p : players()) {
            if (p.getUUID().equals(id)) return p;
        }
        return null;
    }

    /** Sees through a recorded player, or returns to the free camera with {@code null}. */
    public void view(AbstractClientPlayer target) {
        Minecraft client = Minecraft.getInstance();
        following = target == null ? null : target.getUUID();
        client.setCameraEntity(target == null ? client.player : target);
        if (target != null) followPath = false;
    }

    public void nextView() {
        List<AbstractClientPlayer> all = players();
        if (all.isEmpty()) return;
        int at = all.indexOf(player(following));
        view(at + 1 >= all.size() ? null : all.get(at + 1));
    }

    public String viewName() {
        AbstractClientPlayer p = player(following);
        return p == null ? null : p.getName().getString();
    }

    public void addKey() {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        var at = camera.position();
        path.keys().put(position, new CameraPath.Key(at.x, at.y, at.z, camera.yRot(), camera.xRot(),
                Minecraft.getInstance().options.fov().get()));
        savePath();
    }

    public void removeKey() {
        var nearest = path.keys().floorKey(position);
        if (nearest == null) nearest = path.keys().ceilingKey(position);
        if (nearest != null) path.keys().remove(nearest);
        if (path.keys().isEmpty()) followPath = false;
        savePath();
    }

    public void savePath() {
        try {
            path.save(info.folder());
        } catch (IOException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not save the camera path");
        }
    }

    public void exit() {
        Minecraft client = Minecraft.getInstance();
        if (!active()) return;
        client.disconnect(new TitleScreen(), false);
        close();
    }

    private void close() {
        if (channel != null) channel.close();
        info = null;
        listener = null;
        channel = null;
        frames = List.of();
        segments = List.of();
        following = null;
        followPath = false;
        pendingStart = null;
    }
}
