package name.vantaclient.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The local player's running item cooldowns, counted in client ticks. */
public final class CooldownTracker {
    public record Cooldown(Identifier group, int remaining, int total) {}

    private static final Map<Identifier, int[]> ACTIVE = new LinkedHashMap<>();
    private static Object player;

    private CooldownTracker() {}

    public static void started(Identifier group, int ticks) {
        if (ticks > 0) ACTIVE.put(group, new int[] {ticks, ticks});
    }

    public static void cleared(Identifier group) {
        ACTIVE.remove(group);
    }

    public static void tick(Minecraft client) {
        if (client.player != player) {
            player = client.player;
            ACTIVE.clear();
        }
        if (!client.isPaused()) ACTIVE.values().removeIf(ticks -> --ticks[0] <= 0);
    }

    public static List<Cooldown> active() {
        List<Cooldown> list = new ArrayList<>(ACTIVE.size());
        ACTIVE.forEach((group, ticks) -> list.add(new Cooldown(group, ticks[0], ticks[1])));
        return list;
    }
}
