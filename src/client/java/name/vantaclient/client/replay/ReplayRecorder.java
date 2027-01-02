package name.vantaclient.client.replay;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.gui.VantaNotificationManager;
import name.vantaclient.client.feature.ReplayFeature;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.core.Holder;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.PacketListener;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.mojang.datafixers.util.Pair;

/**
 * Records the packets a world is built from.
 *
 * <p>Alongside the stream it keeps the latest packets needed to rebuild the present: one list per loaded
 * chunk and the current scoreboard, teams, weather and player list. A snapshot is those bytes plus the
 * live entities, so starting a segment does not re-serialize the world. Segments go to a rolling buffer
 * (for instant replay), and while a session is being recorded, into its folder as well.
 */
public final class ReplayRecorder {
    private static final int SEGMENT_TICKS = 30 * 20;
    private static final int CHUNK_UPDATE_LIMIT = 256;
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss");

    /** Packets about this player's own screens and controls, or that would talk back to a server. */
    private static final Set<String> SKIPPED = Set.of("bundle", "bundle_delimiter", "login", "respawn",
            "player_position", "player_rotation", "player_look_at", "set_health", "set_experience",
            "player_abilities", "open_screen", "container_set_content", "container_set_slot", "container_set_data",
            "container_close", "open_book", "open_sign_editor", "horse_screen_open", "mount_screen_open",
            "set_player_inventory", "set_cursor_item", "set_held_slot", "set_camera", "keep_alive", "ping",
            "pong_response", "disconnect", "cookie_request", "store_cookie", "transfer", "custom_payload",
            "resource_pack_push", "resource_pack_pop", "start_configuration", "chunk_batch_start",
            "chunk_batch_finished", "award_stats", "command_suggestions", "commands", "recipe_book_add",
            "recipe_book_remove", "recipe_book_settings", "update_recipes", "update_advancements",
            "select_advancements_tab", "cooldown", "show_dialog", "clear_dialog", "tag_query",
            "place_ghost_recipe", "merchant_offers", "ticking_state", "ticking_step", "debug_sample",
            "block_changed_ack", "move_vehicle", "player_combat_end", "player_combat_enter", "player_combat_kill");

    private static final ReplayRecorder INSTANCE = new ReplayRecorder();

    public static ReplayRecorder get() {
        return INSTANCE;
    }

    // What the connection has told us.
    private ClientPacketListener connection;
    private PacketCodec codec;
    private CommonPlayerSpawnInfo spawn;
    private final LinkedHashMap<String, byte[]> state = new LinkedHashMap<>();
    /** The server only sends a clock when it changes, so each one is kept until it is sent again. */
    private final Map<Holder<WorldClock>, Clock> clocks = new HashMap<>();

    private record Clock(long gameTime, ClockNetworkState state) {
        private ClockNetworkState at(long now) {
            return new ClockNetworkState(state.totalTicks() + (long) ((now - gameTime) * state.rate()),
                    state.partialTick(), state.rate());
        }
    }
    private final Map<Long, LinkedHashMap<Object, byte[]>> chunks = new HashMap<>();
    private long unique;

    // The stream being written.
    private SegmentWriter writer;
    private Path live;
    private Path session;
    private String sessionName;
    private long sessionCreated;
    private int sessionStart;
    private int tick;
    private int index;
    private ReplayFiles.Segment current;
    private Path currentPrimary;
    private boolean needWorld;
    private final List<ReplayFiles.Segment> buffered = new ArrayList<>();
    private final List<ReplayFiles.Marker> markers = new ArrayList<>();
    private final Map<Integer, Integer> attacked = new HashMap<>();
    private boolean autoStarted;

    // The recorded player's own changes, which no server packet carries.
    private byte[] selfData;
    private final ItemStack[] selfItems = new ItemStack[EquipmentSlot.values().length];
    private Object selfSwing;

    private ReplayRecorder() {}

    public static Path root() {
        Path root = Minecraft.getInstance().gameDirectory.toPath().resolve("config/vanta/replays");
        try {
            Files.createDirectories(root);
        } catch (IOException ignored) {
            // Starting a recording reports it.
        }
        return root;
    }

    public boolean recording() {
        return session != null;
    }

    public boolean buffering() {
        return writer != null;
    }

    public int recordedTicks() {
        return session == null ? 0 : tick - sessionStart;
    }

    /** The folder being recorded into, so the library does not treat it as interrupted. */
    public Path activeFolder() {
        return session;
    }

    public static void onPacket(Packet<?> packet, PacketListener listener) {
        if (listener instanceof ClientPacketListener play && !ReplayPlayer.get().active()) {
            INSTANCE.handle(packet, play);
        }
    }

    private void handle(Packet<?> packet, ClientPacketListener listener) {
        if (packet instanceof BundlePacket<?>) return; // each part arrives by itself
        if (listener != connection) {
            stop();
            connection = listener;
            codec = null;
            spawn = null;
            autoStarted = false;
            state.clear();
            clocks.clear();
            chunks.clear();
        }
        try {
            String type = packet.type().id().getPath();
            if (packet instanceof ClientboundLoginPacket login) {
                spawn = login.commonPlayerSpawnInfo();
                newWorld();
            } else if (packet instanceof ClientboundRespawnPacket respawn) {
                spawn = respawn.commonPlayerSpawnInfo();
                newWorld();
            }
            marks(packet, type);
            if (SKIPPED.contains(type)) return;
            boolean wanted = ReplayFeature.INSTANCE.isEnabled();
            // The player list is tiny and cannot be rebuilt later, so it is kept even while replay is off.
            if (!wanted && !type.startsWith("player_info") && !type.equals("set_player_team")
                    && !type.equals("set_time")) return;
            byte[] data = codec().encode(packet);
            remember(packet, type, data);
            if (writer != null && !needWorld) write(new ReplayFiles.Frame(tick, false, data));
        } catch (RuntimeException failure) {
            // A modded packet that cannot be written is left out rather than breaking the game.
            System.err.println("[Vanta Replay] Skipped a packet: " + failure);
        }
    }

    private void newWorld() {
        chunks.clear();
        state.keySet().removeIf(key -> key.startsWith("game_event"));
        needWorld = true;
        attacked.clear();
    }

    private PacketCodec codec() {
        if (codec == null) codec = new PacketCodec(connection.registryAccess());
        return codec;
    }

    private void remember(Packet<?> packet, String type, byte[] data) {
        switch (packet) {
            case ClientboundLevelChunkWithLightPacket chunk -> {
                LinkedHashMap<Object, byte[]> entry = new LinkedHashMap<>();
                entry.put("chunk", data);
                chunks.put(ChunkPos.pack(chunk.x(), chunk.z()), entry);
            }
            case ClientboundForgetLevelChunkPacket forget -> chunks.remove(forget.pos().pack());
            case ClientboundBlockUpdatePacket update -> chunkUpdate(update.getPos(), update.getPos(), data);
            case ClientboundBlockEntityDataPacket entity ->
                    chunkUpdate(entity.getPos(), "entity" + entity.getPos().asLong(), data);
            case ClientboundSectionBlocksUpdatePacket section -> {
                BlockPos[] first = new BlockPos[1];
                section.runUpdates((pos, block) -> {
                    if (first[0] == null) first[0] = pos.immutable();
                });
                if (first[0] != null) chunkUpdate(first[0], unique++, data);
            }
            case ClientboundSetTimePacket time -> time.clockUpdates().forEach((clock, now) ->
                    clocks.put(clock, new Clock(time.gameTime(), now)));
            case ClientboundSetScorePacket score ->
                    state.put("score " + score.owner() + " " + score.objectiveName(), data);
            case ClientboundGameEventPacket event -> {
                var kind = event.getEvent();
                if (kind == ClientboundGameEventPacket.START_RAINING || kind == ClientboundGameEventPacket.STOP_RAINING) {
                    state.put("game_event rain", data);
                } else if (kind == ClientboundGameEventPacket.RAIN_LEVEL_CHANGE) {
                    state.put("game_event rain level", data);
                } else if (kind == ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE) {
                    state.put("game_event thunder", data);
                }
            }
            case ClientboundPlayerInfoUpdatePacket info -> {
                // Latency alone changes constantly and is not worth keeping.
                if (!info.actions().equals(java.util.EnumSet.of(
                        ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY))) state.put(type + " " + unique++, data);
            }
            default -> {
                switch (type) {
                    case "set_chunk_cache_center", "set_chunk_cache_radius", "set_simulation_distance",
                         "tab_list", "set_default_spawn_position", "initialize_border", "set_border_center",
                         "set_border_size", "set_border_lerp_size" -> {
                        state.remove(type);
                        state.put(type, data);
                    }
                    case "player_info_remove", "set_player_team", "set_objective", "set_display_objective",
                         "reset_score", "boss_event" -> state.put(type + " " + unique++, data);
                    default -> {
                    }
                }
            }
        }
        if (state.size() > 8000) state.remove(state.keySet().iterator().next());
    }

    private void chunkUpdate(BlockPos pos, Object key, byte[] data) {
        int x = SectionPos.blockToSectionCoord(pos.getX());
        int z = SectionPos.blockToSectionCoord(pos.getZ());
        long id = ChunkPos.pack(x, z);
        LinkedHashMap<Object, byte[]> entry = chunks.get(id);
        if (entry == null) return;
        entry.remove(key);
        entry.put(key, data);
        // A busy chunk is folded back into one packet so its list cannot grow without end.
        // The update being handled has not reached the world yet, so it stays after the fresh copy.
        if (entry.size() > CHUNK_UPDATE_LIMIT) {
            byte[] fresh = serialize(x, z);
            if (fresh != null) {
                entry.clear();
                entry.put("chunk", fresh);
                entry.put(key, data);
            }
        }
    }

    private byte[] serialize(int x, int z) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        if (!(level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) return null;
        return codec().encode(new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null));
    }

    // ---- per tick ------------------------------------------------------------------------------

    public void tick(Minecraft client) {
        if (ReplayPlayer.get().active()) return;
        if (writer != null) {
            String error = writer.pollError();
            if (error != null) VantaNotificationManager.error("Vanta Replay", "Could not write: " + error);
        }
        if (client.level == null || client.player == null || client.getConnection() != connection) {
            if (writer != null) stop();
            return;
        }
        DropperUtilsConfig config = DropperUtilsConfig.get();
        boolean enabled = ReplayFeature.INSTANCE.isEnabled();
        if (enabled && config.replayAutoRecord && !autoStarted) {
            autoStarted = true;
            startSession();
        }
        boolean wanted = enabled && (session != null || config.replayBufferSeconds > 0);
        if (!wanted) {
            if (writer != null) stop();
            return;
        }
        if (writer == null && !open()) return;
        tick++;
        if (needWorld || current == null) {
            // Wait until the new world has chunks, then describe it from the start.
            if (client.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen) return;
            segment(true);
        } else if (tick - current.startTick() >= SEGMENT_TICKS) {
            segment(false);
        }
        self(client.player);
        if (tick % 100 == 0) {
            writer.flush();
            saveSessionInfo(false);
        }
    }

    private boolean open() {
        if (connection == null) return false;
        if (spawn == null) {
            ClientLevel level = Minecraft.getInstance().level;
            spawn = new CommonPlayerSpawnInfo(level.dimensionTypeRegistration(), level.dimension(), 0L,
                    GameType.SURVIVAL, null, false, false, Optional.empty(), 0, level.getSeaLevel());
        }
        sweep();
        try {
            live = Files.createTempDirectory(root(), ".live-");
            byte[] registries = ReplayRegistries.save(connection.registryAccess());
            Files.write(live.resolve("registries.bin"), registries);
        } catch (IOException | RuntimeException failure) {
            VantaNotificationManager.error("Vanta Replay", "Could not start recording: " + failure.getMessage());
            failure.printStackTrace();
            ReplayFeature.INSTANCE.setEnabled(false);
            return false;
        }
        writer = new SegmentWriter();
        tick = 0;
        index = 0;
        current = null;
        needWorld = true;
        buffered.clear();
        markers.clear();
        Arrays.fill(selfItems, null);
        selfData = null;
        backfill();
        return true;
    }

    /** Chunks that arrived while replay was off are written from the world once. */
    /** Removes buffers left behind by a game that did not close cleanly. */
    private static void sweep() {
        try (var folders = Files.list(root())) {
            long old = System.currentTimeMillis() - 60 * 60 * 1000;
            for (Path folder : folders.filter(f -> f.getFileName().toString().startsWith(".live-")).toList()) {
                if (Files.getLastModifiedTime(folder).toMillis() < old) ReplayFiles.delete(folder);
            }
        } catch (IOException ignored) {
            // Leftovers only cost space.
        }
    }

    private void backfill() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        int radius = client.options.getEffectiveRenderDistance() + 1;
        ChunkPos centre = client.player.chunkPosition();
        for (int x = centre.x() - radius; x <= centre.x() + radius; x++) {
            for (int z = centre.z() - radius; z <= centre.z() + radius; z++) {
                long id = ChunkPos.pack(x, z);
                if (chunks.containsKey(id)) continue;
                byte[] data = serialize(x, z);
                if (data == null) continue;
                LinkedHashMap<Object, byte[]> entry = new LinkedHashMap<>();
                entry.put("chunk", data);
                chunks.put(id, entry);
            }
        }
    }

    private void write(ReplayFiles.Frame frame) {
        if (!writer.write(frame)) {
            // The disk fell behind. Dropping packets would corrupt the world, so start again from a snapshot.
            VantaNotificationManager.warning("Vanta Replay", "The disk cannot keep up; recording skipped a moment.");
            needWorld = true;
        }
    }

    // ---- segments ------------------------------------------------------------------------------

    private void segment(boolean newWorld) {
        finishSegment();
        needWorld = false;
        String name = ReplayFiles.Segment.name(index, tick, newWorld);
        Path buffer = live.resolve(name);
        Path primary = session != null ? session.resolve(name) : buffer;
        current = new ReplayFiles.Segment(buffer, index, tick, newWorld);
        currentPrimary = primary;
        index++;
        writer.open(primary);
        if (!primary.equals(buffer)) {
            writer.run(() -> {
                try {
                    Files.createLink(buffer, primary);
                } catch (IOException | UnsupportedOperationException noLinks) {
                    // Copied when the segment closes instead.
                }
            });
        }
        snapshot();
        trim();
    }

    private void finishSegment() {
        if (current == null) return;
        writer.closeSegment();
        Path buffer = current.file();
        Path primary = currentPrimary;
        if (!primary.equals(buffer)) {
            writer.run(() -> {
                if (!Files.exists(buffer)) Files.copy(primary, buffer);
            });
        }
        buffered.add(current);
        current = null;
    }

    /** Drops buffered segments that end before the instant replay window starts. */
    private void trim() {
        int from = tick - DropperUtilsConfig.get().replayBufferSeconds * 20;
        while (buffered.size() > 1 && buffered.get(1).startTick() <= from) {
            Path old = buffered.removeFirst().file();
            writer.run(() -> Files.deleteIfExists(old));
        }
    }

    private void snapshot() {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        LocalPlayer self = client.player;
        PacketCodec encoder = codec();
        List<byte[]> out = new ArrayList<>();
        out.add(encoder.encode(new ClientboundLoginPacket(ReplayPlayer.VIEWER_ID, level.getLevelData().isHardcore(),
                Set.of(level.dimension()), 1, client.options.getEffectiveRenderDistance() + 2, 12, false, false, false,
                new CommonPlayerSpawnInfo(spawn.dimensionType(), spawn.dimension(), spawn.seed(), GameType.SPECTATOR,
                        Optional.empty(), spawn.isDebug(), spawn.isFlat(), Optional.empty(), 0, spawn.seaLevel()), false, false)));
        out.addAll(state.values());
        long now = level.getGameTime();
        Map<Holder<WorldClock>, ClockNetworkState> times = new HashMap<>();
        clocks.forEach((clock, last) -> times.put(clock, last.at(now)));
        out.add(encoder.encode(new ClientboundSetTimePacket(now, times)));
        out.add(encoder.encode(new ClientboundSetChunkCacheCenterPacket(self.chunkPosition().x(), self.chunkPosition().z())));
        out.add(encoder.encode(new ClientboundGameEventPacket(ClientboundGameEventPacket.LEVEL_CHUNKS_LOAD_START, 0)));
        chunks.values().forEach(entry -> out.addAll(entry.values()));
        for (Entity entity : level.entitiesForRendering()) add(out, encoder, entity);
        out.add(encoder.encode(new ClientboundPlayerPositionPacket(0,
                new net.minecraft.world.entity.PositionMoveRotation(self.position(), net.minecraft.world.phys.Vec3.ZERO,
                        self.getYRot(), self.getXRot()), Set.of())));
        for (byte[] data : out) write(new ReplayFiles.Frame(tick, true, data));
        selfData = null;
        Arrays.fill(selfItems, null);
    }

    private static void add(List<byte[]> out, PacketCodec encoder, Entity entity) {
        try {
            int data = 0;
            if (entity instanceof FallingBlockEntity falling) data = Block.getId(falling.getBlockState());
            else if (entity instanceof HangingEntity hanging) data = hanging.getDirection().get3DDataValue();
            else if (entity instanceof Projectile projectile && projectile.getOwner() != null) {
                data = projectile.getOwner().getId();
            }
            out.add(encoder.encode(new ClientboundAddEntityPacket(entity.getId(), entity.getUUID(), entity.getX(),
                    entity.getY(), entity.getZ(), entity.getXRot(), entity.getYRot(), entity.getType(), data,
                    entity.getDeltaMovement(), entity.getYHeadRot())));
            var values = entity.getEntityData().getNonDefaultValues();
            if (values != null) out.add(encoder.encode(new ClientboundSetEntityDataPacket(entity.getId(), values)));
            if (entity instanceof LivingEntity living) {
                List<Pair<EquipmentSlot, ItemStack>> worn = new ArrayList<>();
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    ItemStack stack = living.getItemBySlot(slot);
                    if (!stack.isEmpty()) worn.add(Pair.of(slot, stack.copy()));
                }
                if (!worn.isEmpty()) out.add(encoder.encode(new ClientboundSetEquipmentPacket(entity.getId(), worn)));
            }
            if (!entity.getPassengers().isEmpty()) out.add(encoder.encode(new ClientboundSetPassengersPacket(entity)));
        } catch (RuntimeException unwritable) {
            System.err.println("[Vanta Replay] Left out " + entity.getType() + ": " + unwritable);
        }
    }

    private void self(LocalPlayer player) {
        PacketCodec encoder = codec();
        write(new ReplayFiles.Frame(tick, false, encoder.encode(ClientboundEntityPositionSyncPacket.of(player))));
        write(new ReplayFiles.Frame(tick, false, encoder.encode(
                new ClientboundRotateHeadPacket(player, (byte) Math.floor(player.getYHeadRot() * 256.0f / 360.0f)))));
        // Every value, defaults included: one that goes back to its default (gliding, crouching,
        // sprinting) has to be written too, or the replay stays stuck in it.
        List<net.minecraft.network.syncher.SynchedEntityData.DataValue<?>> values = new ArrayList<>();
        for (var item : ((name.vantaclient.mixin.SynchedEntityDataAccessor) player.getEntityData()).vanta$items()) {
            values.add(item.value());
        }
        {
            byte[] data = encoder.encode(new ClientboundSetEntityDataPacket(player.getId(), values));
            if (!Arrays.equals(data, selfData)) {
                selfData = data;
                write(new ReplayFiles.Frame(tick, false, data));
            }
        }
        List<Pair<EquipmentSlot, ItemStack>> changed = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            ItemStack last = selfItems[slot.ordinal()];
            if (last == null || !ItemStack.matches(last, stack)) {
                selfItems[slot.ordinal()] = stack.copy();
                changed.add(Pair.of(slot, stack.copy()));
            }
        }
        if (!changed.isEmpty()) {
            write(new ReplayFiles.Frame(tick, false,
                    encoder.encode(new ClientboundSetEquipmentPacket(player.getId(), changed))));
        }
        // Each swing starts with a new description, so a second one straight after the first still shows.
        var swing = player.getCurrentSwing();
        if (swing != null && swing != selfSwing) {
            write(new ReplayFiles.Frame(tick, false, encoder.encode(
                    new net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket(player, swing.hand(),
                            swing.animation()))));
        }
        selfSwing = swing;
    }

    // ---- markers -------------------------------------------------------------------------------

    public void mark(String kind, String label) {
        if (writer == null) return;
        markers.add(new ReplayFiles.Marker(tick, kind, label));
        saveSessionMarkers();
    }

    private void marks(Packet<?> packet, String type) {
        Minecraft client = Minecraft.getInstance();
        if (writer == null || client.level == null || client.player == null) return;
        if (type.equals("player_combat_kill")) {
            mark("death", "You died");
        } else if (packet instanceof ClientboundDamageEventPacket damage) {
            if (damage.sourceCauseId() == client.player.getId() && damage.entityId() != client.player.getId()
                    && client.level.getEntity(damage.entityId()) instanceof Player target) {
                Integer last = attacked.put(damage.entityId(), tick);
                if (last == null || tick - last > 100) mark("combat", "Fight with " + target.getName().getString());
            }
        } else if (packet instanceof ClientboundEntityEventPacket event) {
            Entity entity = event.getEntity(client.level);
            if (!(entity instanceof Player player)) return;
            Integer last = attacked.get(entity.getId());
            if (event.getEventId() == 3 && last != null && tick - last <= 100) {
                attacked.remove(entity.getId());
                mark("kill", "Killed " + player.getName().getString());
            } else if (event.getEventId() == 35) {
                mark("totem", player.getName().getString() + " popped a totem");
            }
        }
    }

    // ---- sessions and clips ---------------------------------------------------------------------

    public void startSession() {
        Minecraft client = Minecraft.getInstance();
        if (session != null || client.level == null || !ReplayFeature.INSTANCE.isEnabled()) return;
        if (writer == null && !open()) return;
        try {
            sessionCreated = System.currentTimeMillis();
            sessionName = LocalDateTime.now().format(NAME) + " " + serverName();
            session = freeFolder(sessionName);
            Files.createDirectories(session);
            Files.copy(live.resolve("registries.bin"), session.resolve("registries.bin"));
        } catch (IOException failure) {
            session = null;
            VantaNotificationManager.error("Vanta Replay", "Could not start recording: " + failure.getMessage());
            return;
        }
        markers.removeIf(marker -> marker.tick() < tick);
        sessionStart = tick;
        // A fresh snapshot, so the session begins now and stands on its own.
        if (current != null) segment(false);
        saveSessionInfo(false);
        VantaNotificationManager.success("Vanta Replay", "Recording started");
    }

    public void stopSession() {
        if (session == null) return;
        finishSegment();
        saveSessionInfo(true);
        saveSessionMarkers();
        session = null;
        needWorld = true;
        VantaNotificationManager.success("Vanta Replay", "Recording saved");
    }

    private void saveSessionInfo(boolean complete) {
        if (session == null) return;
        ReplayFiles.Info info = new ReplayFiles.Info(session, sessionName, sessionCreated, tick - sessionStart, 0,
                version(), serverName(), false, complete, 0);
        writer.run(() -> ReplayFiles.writeInfo(info));
    }

    private void saveSessionMarkers() {
        if (session == null) return;
        Path folder = session;
        List<ReplayFiles.Marker> copy = rebase(sessionStart);
        writer.run(() -> ReplayFiles.writeMarkers(folder, copy));
    }

    private List<ReplayFiles.Marker> rebase(int from) {
        return markers.stream().filter(m -> m.tick() >= from)
                .map(m -> new ReplayFiles.Marker(m.tick() - from, m.kind(), m.label())).toList();
    }

    /** Copies the last {@code seconds} out of the rolling buffer without pausing the recording. */
    public void saveClip(int seconds) {
        if (writer == null || current == null) {
            VantaNotificationManager.warning("Vanta Replay", "Turn on Replay with an instant replay length first");
            return;
        }
        int from = Math.max(0, tick - seconds * 20);
        List<ReplayFiles.Segment> all = new ArrayList<>(buffered);
        all.add(current);
        int first = 0;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).startTick() <= from) first = i;
        }
        List<ReplayFiles.Segment> parts = List.copyOf(all.subList(first, all.size()));
        int base = parts.getFirst().startTick();
        String name = "Clip " + LocalDateTime.now().format(NAME) + " " + serverName();
        Path folder = freeFolder(name);
        Path open = currentPrimary;
        Path currentBuffer = current.file();
        Path registries = live.resolve("registries.bin");
        List<ReplayFiles.Marker> marks = rebase(base);
        ReplayFiles.Info info = new ReplayFiles.Info(folder, name, System.currentTimeMillis(), tick - base,
                Math.max(0, from - base), version(), serverName(), false, true, 0);
        writer.flush();
        writer.run(() -> {
            Files.createDirectories(folder);
            Files.copy(registries, folder.resolve("registries.bin"), StandardCopyOption.REPLACE_EXISTING);
            for (ReplayFiles.Segment part : parts) {
                Path source = part.file().equals(currentBuffer) ? open : part.file();
                Files.copy(source, folder.resolve(source.getFileName()));
            }
            ReplayFiles.writeMarkers(folder, marks);
            ReplayFiles.writeInfo(info);
        });
        VantaNotificationManager.success("Vanta Replay", "Saved the last " + (tick - from) / 20 + " seconds");
    }

    /** Ends everything for this connection; the session, if any, is closed properly. */
    public void stop() {
        if (writer == null) return;
        stopSession();
        finishSegment();
        Path folder = live;
        writer.run(() -> ReplayFiles.delete(folder));
        writer.shutdown();
        writer = null;
        buffered.clear();
        markers.clear();
    }

    private static Path freeFolder(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9._ -]", "_");
        Path folder = root().resolve(safe);
        for (int n = 2; Files.exists(folder); n++) folder = root().resolve(safe + " " + n);
        return folder;
    }

    private static String serverName() {
        Minecraft client = Minecraft.getInstance();
        var server = client.getCurrentServer();
        if (server != null) return server.ip;
        var local = client.getSingleplayerServer();
        return local == null ? "World" : local.getWorldData().getLevelName();
    }

    private static String version() {
        return SharedConstants.getCurrentVersion().name();
    }

    /** Turns packets into the same bytes the network would carry. */
    static final class PacketCodec {
        private final net.minecraft.network.codec.StreamCodec<ByteBuf, Packet<? super ClientGamePacketListener>> codec;

        PacketCodec(net.minecraft.core.RegistryAccess access) {
            codec = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(access)).codec();
        }

        @SuppressWarnings("unchecked")
        byte[] encode(Packet<?> packet) {
            ByteBuf buffer = Unpooled.buffer();
            try {
                codec.encode(buffer, (Packet<? super ClientGamePacketListener>) packet);
                byte[] data = new byte[buffer.readableBytes()];
                buffer.readBytes(data);
                return data;
            } finally {
                buffer.release();
            }
        }

        Packet<? super ClientGamePacketListener> decode(byte[] data) {
            return codec.decode(Unpooled.wrappedBuffer(data));
        }
    }
}
