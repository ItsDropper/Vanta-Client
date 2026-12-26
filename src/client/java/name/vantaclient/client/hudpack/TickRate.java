package name.vantaclient.client.hudpack;

/** Estimates the server's tick rate from how fast its world time advances. */
public final class TickRate {
    private static final double[] SAMPLES = new double[5];

    private static int count;
    private static int next;
    private static long lastGameTime = -1L;
    private static long lastNanos;

    private TickRate() {
    }

    /** Called on the client thread each time the server sends the world time. */
    public static void onTimeUpdate(long gameTime) {
        long now = System.nanoTime();
        long ticks = gameTime - lastGameTime;
        long nanos = now - lastNanos;
        boolean continuous = lastGameTime >= 0 && ticks > 0 && ticks <= 100;
        lastGameTime = gameTime;
        lastNanos = now;
        if (!continuous || nanos <= 0) {
            count = 0;
            next = 0;
            return;
        }
        SAMPLES[next] = Math.min(20.0, ticks * 1.0e9 / nanos);
        next = (next + 1) % SAMPLES.length;
        count = Math.min(count + 1, SAMPLES.length);
    }

    static void reset() {
        lastGameTime = -1L;
        count = 0;
        next = 0;
    }

    /** Ticks per second, or a negative value until the server has sent enough updates. */
    static double current() {
        if (count == 0) return -1.0;
        double total = 0;
        for (int i = 0; i < count; i++) total += SAMPLES[i];
        return total / count;
    }
}
