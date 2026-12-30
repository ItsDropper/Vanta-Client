package name.vantaclient.client.util;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Totem pops per player, from the events the server already sends to draw them. */
public final class PopTracker {
    public record Pops(String name, int count) {}

    private static final Map<UUID, Pops> PLAYERS = new LinkedHashMap<>();
    private static Object level;

    private PopTracker() {}

    public static void popped(UUID id, String name) {
        Pops before = PLAYERS.remove(id);
        PLAYERS.put(id, new Pops(name, before == null ? 1 : before.count() + 1));
    }

    public static void died(UUID id) {
        PLAYERS.remove(id);
    }

    public static void tick(Minecraft client) {
        if (client.level != level) {
            level = client.level;
            PLAYERS.clear();
        }
    }

    /** The most recent first. */
    public static List<Pops> recent(int limit) {
        List<Pops> all = new ArrayList<>(PLAYERS.values());
        List<Pops> result = new ArrayList<>();
        for (int i = all.size() - 1; i >= 0 && result.size() < limit; i--) result.add(all.get(i));
        return result;
    }
}
