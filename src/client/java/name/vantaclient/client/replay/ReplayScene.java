package name.vantaclient.client.replay;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Puts the project's changes onto the replayed world, over whatever the recording says. */
final class ReplayScene {
    private static final int FIRST_ACTOR_ID = 0x60000000;
    private static final Map<String, Supplier<PlayerSkin>> SKINS = new HashMap<>();

    /** A player added to the scene, wearing a skin of its own. */
    private static final class ActorPlayer extends RemotePlayer {
        private Supplier<PlayerSkin> skin;

        private ActorPlayer(ClientLevel level, GameProfile profile) {
            super(level, profile);
        }

        @Override
        public PlayerSkin getSkin() {
            Supplier<PlayerSkin> supplier = skin;
            return supplier != null ? supplier.get() : super.getSkin();
        }
    }

    private final Map<UUID, ActorPlayer> actors = new HashMap<>();
    private int nextId = FIRST_ACTOR_ID;

    /** The world was rebuilt, so nothing added to the old one exists any more. */
    void reset() {
        actors.clear();
    }

    boolean isActor(Entity entity) {
        return entity instanceof ActorPlayer;
    }

    void apply(ReplayProject project, int position, ClientPacketListener listener) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Map<UUID, ReplayProject.Actor> wanted = new HashMap<>();
        Map<Long, Integer> blocks = new HashMap<>();
        List<UUID> hidden = new ArrayList<>();
        for (ReplayProject.Change change : project.changes()) {
            if (change.from() > position) continue;
            switch (change) {
                case ReplayProject.BlockChange b -> blocks.put(b.pos(), b.state());
                case ReplayProject.Hidden h -> hidden.add(h.entity());
                case ReplayProject.Actor a -> wanted.put(a.id(), a);
            }
        }
        blocks.forEach((packed, id) -> {
            BlockPos pos = BlockPos.of(packed);
            BlockState state = Block.stateById(id);
            if (level.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))
                    && level.getBlockState(pos) != state) {
                level.setBlock(pos, state, 18);
            }
        });
        if (!hidden.isEmpty()) {
            List<Entity> gone = new ArrayList<>();
            for (Entity entity : level.entitiesForRendering()) {
                if (hidden.contains(entity.getUUID())) gone.add(entity);
            }
            for (Entity entity : gone) level.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
        }
        actors.entrySet().removeIf(entry -> {
            if (wanted.containsKey(entry.getKey())) return false;
            level.removeEntity(entry.getValue().getId(), Entity.RemovalReason.DISCARDED);
            return true;
        });
        wanted.forEach((id, actor) -> {
            ActorPlayer there = actors.get(id);
            if (there == null || there.isRemoved()) actors.put(id, spawn(level, listener, actor));
        });
    }

    private ActorPlayer spawn(ClientLevel level, ClientPacketListener listener, ReplayProject.Actor actor) {
        ActorPlayer player = new ActorPlayer(level, new GameProfile(actor.id(), actor.name()));
        player.setId(nextId++);
        // Skin layers come from a recorded player; the pose is then set from the actor.
        AbstractClientPlayer template = null;
        for (AbstractClientPlayer other : level.players()) {
            if (other.getId() == ReplayPlayer.VIEWER_ID || other instanceof ActorPlayer) continue;
            if (template == null || other.getUUID().equals(actor.copyOf())) template = other;
        }
        if (template != null) {
            var values = template.getEntityData().getNonDefaultValues();
            if (values != null) player.getEntityData().assignValues(values);
        }
        player.snapTo(actor.x(), actor.y(), actor.z(), actor.yaw(), 0);
        player.setYHeadRot(actor.yaw());
        player.setYBodyRot(actor.yaw());
        player.setShiftKeyDown(actor.sneaking());
        player.setPose(actor.sneaking() ? Pose.CROUCHING : Pose.STANDING);
        EquipmentSlot[] slots = EquipmentSlot.values();
        for (int i = 0; i < slots.length; i++) {
            String item = i < actor.items().size() ? actor.items().get(i) : "";
            Identifier key = item.isEmpty() ? null : Identifier.tryParse(item);
            player.setItemSlot(slots[i],
                    key == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(key)));
        }
        if (actor.copyOf() != null && listener.getPlayerInfo(actor.copyOf()) != null) {
            var info = listener.getPlayerInfo(actor.copyOf());
            player.skin = info::getSkin;
        } else {
            player.skin = named(actor.name());
        }
        level.addEntity(player);
        return player;
    }

    /** The skin of an account, looked up in the background; the default skin until it arrives. */
    private static Supplier<PlayerSkin> named(String name) {
        Supplier<PlayerSkin> known = SKINS.get(name);
        if (known != null) return known;
        Minecraft client = Minecraft.getInstance();
        CompletableFuture<Supplier<PlayerSkin>> lookup = CompletableFuture
                .supplyAsync(() -> client.services().profileResolver().fetchByName(name), Util.backgroundExecutor())
                .thenApplyAsync(found -> found
                        .map(profile -> client.getSkinManager().createLookup(profile, false)).orElse(null), client);
        Supplier<PlayerSkin> supplier = () -> {
            Supplier<PlayerSkin> skin = lookup.isCompletedExceptionally() ? null : lookup.getNow(null);
            return skin != null ? skin.get()
                    : net.minecraft.client.resources.DefaultPlayerSkin.get(new GameProfile(UUID.nameUUIDFromBytes(
                            name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
        };
        SKINS.put(name, supplier);
        return supplier;
    }
}
