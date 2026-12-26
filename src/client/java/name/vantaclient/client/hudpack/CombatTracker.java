package name.vantaclient.client.hudpack;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;

/**
 * Follows the player's own hits for the combo and reach HUDs. A hit counts only once the server
 * reports the damage, so blocked, invulnerable and out-of-range swings are ignored.
 */
public final class CombatTracker {
    private static final long TIMEOUT_MS = 3_000L;

    private static int swungAt = -1;
    private static double swungReach;
    private static int combo;
    private static int comboTarget = -1;
    private static double reach;
    private static long lastHitAt;

    private CombatTracker() {
    }

    static void register() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && player == Minecraft.getInstance().player) {
                swungAt = entity.getId();
                swungReach = Math.sqrt(entity.getBoundingBox().distanceToSqr(player.getEyePosition()));
            }
            return InteractionResult.PASS;
        });
    }

    /** Called on the client thread for every damage the server reports. */
    public static void onDamage(int targetId, int causeId) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (targetId == player.getId()) {
            combo = 0;
            return;
        }
        if (causeId != player.getId()) return;
        long now = System.currentTimeMillis();
        combo = targetId == comboTarget && now - lastHitAt <= TIMEOUT_MS ? combo + 1 : 1;
        comboTarget = targetId;
        lastHitAt = now;
        if (targetId == swungAt) {
            reach = swungReach;
            swungAt = -1;
        }
    }

    static boolean fighting() {
        return System.currentTimeMillis() - lastHitAt <= TIMEOUT_MS;
    }

    static int combo() {
        return fighting() ? combo : 0;
    }

    /** Distance of the last confirmed hit in blocks, or a negative value when there was no recent one. */
    static double reach() {
        return fighting() && reach > 0 ? reach : -1.0;
    }
}
