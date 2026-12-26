package name.vantaclient.client.hudpack;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Follows the player's own hits for the combo and reach HUDs. Only observes; never changes an attack. */
final class CombatTracker {
    private static final long TIMEOUT_MS = 3_000L;

    private static int combo;
    private static double reach;
    private static long lastHitAt;
    private static int lastHurtTime;

    private CombatTracker() {
    }

    static void register() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && player == Minecraft.getInstance().player
                    && entity instanceof LivingEntity target) {
                record(player, target);
            }
            return InteractionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            int hurtTime = client.player == null ? 0 : client.player.hurtTime;
            if (hurtTime > lastHurtTime) combo = 0;
            lastHurtTime = hurtTime;
        });
    }

    private static void record(Player player, LivingEntity target) {
        // A target still flashing from the previous hit takes no new damage, so spam clicks don't count.
        if (target.hurtTime > 0) return;
        long now = System.currentTimeMillis();
        combo = now - lastHitAt > TIMEOUT_MS ? 1 : combo + 1;
        reach = Math.sqrt(target.getBoundingBox().distanceToSqr(player.getEyePosition()));
        lastHitAt = now;
    }

    private static boolean recent() {
        return System.currentTimeMillis() - lastHitAt <= TIMEOUT_MS;
    }

    static int combo() {
        return recent() ? combo : 0;
    }

    /** Distance of the last hit in blocks, or a negative value when there was no recent hit. */
    static double reach() {
        return recent() ? reach : -1.0;
    }
}
