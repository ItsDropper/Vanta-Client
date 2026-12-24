package name.vantaclient.legacy;

/** Counts consecutive hits landed without being hit. A hit counts when the server reports damage
 * to the entity the player just attacked. Times are in milliseconds. */
final class ComboTracker {
    static final long CONFIRM_WINDOW_MS = 500;
    static final long IDLE_RESET_MS = 2000;

    private static final int NONE = Integer.MIN_VALUE;

    private int target = NONE;
    private long attackedAt;
    private long lastHitAt;
    private int combo;

    void attack(int entityId, long now) {
        target = entityId;
        attackedAt = now;
    }

    void hurt(int entityId, boolean self, long now) {
        if (self) {
            reset();
        } else if (entityId == target && now - attackedAt <= CONFIRM_WINDOW_MS) {
            combo = combo(now) + 1;
            lastHitAt = now;
            target = NONE;
        }
    }

    int combo(long now) {
        return now - lastHitAt > IDLE_RESET_MS ? 0 : combo;
    }

    void reset() {
        combo = 0;
        target = NONE;
    }
}
