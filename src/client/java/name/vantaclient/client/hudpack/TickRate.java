package name.vantaclient.client.hudpack;

import java.util.ArrayDeque;

/** Estimates the server's tick rate from how fast its world time advances over a few seconds. */
public final class TickRate {
    private static final long WINDOW_NANOS = 5_000_000_000L;
    private static final long MIN_SPAN_NANOS = 900_000_000L;
    /** A longer silence is a stall or a pause, and would drag the average down for seconds afterwards. */
    private static final long MAX_GAP_NANOS = 5_000_000_000L;

    private record Sample(long nanos, long gameTime) {}

    private static final ArrayDeque<Sample> SAMPLES = new ArrayDeque<>();
    private static double current = -1.0;

    private TickRate() {
    }

    /** Called on the client thread each time the server sends the world time. */
    public static void onTimeUpdate(long gameTime, float targetRate, boolean frozen) {
        long now = System.nanoTime();
        if (frozen) {
            reset();
            return;
        }
        Sample last = SAMPLES.peekLast();
        if (last != null) {
            long ticks = gameTime - last.gameTime();
            long gap = now - last.nanos();
            // Time set backwards, or further forwards than any server could have ticked.
            if (ticks <= 0 || gap > MAX_GAP_NANOS || ticks > gap / 1.0e9 * targetRate * 5 + 100) reset();
        }
        SAMPLES.addLast(new Sample(now, gameTime));
        while (SAMPLES.size() > 3 && now - SAMPLES.peekFirst().nanos() > WINDOW_NANOS) SAMPLES.removeFirst();
        Sample first = SAMPLES.peekFirst();
        if (now - first.nanos() >= MIN_SPAN_NANOS) {
            current = Math.min(targetRate, (gameTime - first.gameTime()) * 1.0e9 / (now - first.nanos()));
        }
    }

    static void reset() {
        SAMPLES.clear();
        current = -1.0;
    }

    /** Ticks per second, or a negative value until the server has sent enough updates. */
    static double current() {
        return current;
    }
}
