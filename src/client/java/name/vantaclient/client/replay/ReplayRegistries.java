package name.vantaclient.client.replay;

import io.netty.buffer.Unpooled;
import name.vantaclient.mixin.TagSerializationAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.RegistryDataCollector;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySynchronization;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagNetworkSerialization;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** The server's data registries and tags, saved whole so a replay opens without that server. */
final class ReplayRegistries {
    private ReplayRegistries() {}

    static byte[] save(RegistryAccess access) {
        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Map<ResourceKey<? extends Registry<?>>, List<RegistrySynchronization.PackedRegistryEntry>> contents =
                    new LinkedHashMap<>();
            RegistrySynchronization.packRegistries(access.createSerializationContext(NbtOps.INSTANCE), access,
                    Set.of(), contents::put);
            out.writeVarInt(contents.size());
            contents.forEach((key, entries) -> {
                out.writeIdentifier(key.identifier());
                out.writeVarInt(entries.size());
                for (RegistrySynchronization.PackedRegistryEntry entry : entries) {
                    out.writeIdentifier(entry.id());
                    out.writeBoolean(entry.data().isPresent());
                    entry.data().ifPresent(out::writeNbt);
                }
            });
            List<RegistryAccess.RegistryEntry<?>> registries = access.registries().toList();
            out.writeVarInt(registries.size());
            for (RegistryAccess.RegistryEntry<?> entry : registries) {
                out.writeIdentifier(entry.key().identifier());
                TagNetworkSerialization.NetworkPayload.STREAM_CODEC.encode(out,
                        TagSerializationAccessor.vanta$serialize(entry.value()));
            }
            byte[] bytes = new byte[out.readableBytes()];
            out.readBytes(bytes);
            return bytes;
        } finally {
            out.release();
        }
    }

    static RegistryAccess.Frozen load(Path file) throws IOException {
        FriendlyByteBuf in = new FriendlyByteBuf(Unpooled.wrappedBuffer(Files.readAllBytes(file)));
        RegistryDataCollector collector = new RegistryDataCollector();
        for (int registries = in.readVarInt(); registries > 0; registries--) {
            ResourceKey<Registry<Object>> key = ResourceKey.createRegistryKey(in.readIdentifier());
            int size = in.readVarInt();
            List<RegistrySynchronization.PackedRegistryEntry> entries = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                Identifier id = in.readIdentifier();
                Optional<Tag> data = in.readBoolean() ? Optional.of(in.readNbt(net.minecraft.nbt.NbtAccounter.unlimitedHeap()))
                        : Optional.empty();
                entries.add(new RegistrySynchronization.PackedRegistryEntry(id, data));
            }
            collector.appendContents(key, entries);
        }
        Map<ResourceKey<? extends Registry<?>>, TagNetworkSerialization.NetworkPayload> tags = new HashMap<>();
        for (int registries = in.readVarInt(); registries > 0; registries--) {
            ResourceKey<Registry<Object>> key = ResourceKey.createRegistryKey(in.readIdentifier());
            tags.put(key, TagNetworkSerialization.NetworkPayload.STREAM_CODEC.decode(in));
        }
        collector.appendTags(tags);
        return collector.collectGameRegistries(Minecraft.getInstance().getResourceManager(),
                RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY), false);
    }
}
