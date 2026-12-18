package name.vantaclient.client.util;

/**
 * Notices a frame rate that stays low while playing, so the player can be pointed at the Performance
 * preset. The decision is pure and takes one frame-rate sample per second; the caller decides which
 * seconds count (in a world, no menu open, past the loading hitch).
 */
public final class FpsAdvisor {
    /** Seconds after joining a world that are ignored while chunks load and shaders compile. */
    public static final int WARMUP_SECONDS = 30;
    /** Seconds of samples that must agree before anything is suggested. */
    public static final int WINDOW_SECONDS = 90;
    public static final long NOTICE_INTERVAL_MILLIS = 7L * 24L * 60L * 60L * 1000L;
    /** Average below this is "low". */
    public static final int LOW_AVERAGE_FPS = 45;
    /** And most seconds must also be under this, so one long stutter in a smooth session does not count. */
    public static final int LOW_SECOND_FPS = 55;
    /** At or below this view distance the Performance preset would change little. */
    public static final int LEAN_RENDER_DISTANCE = 8;

    private static final int[] samples = new int[WINDOW_SECONDS];
    private static int count;
    private static int next;

    private FpsAdvisor() {}

    /** True when the samples fill a window, average under {@link #LOW_AVERAGE_FPS} and mostly sit under {@link #LOW_SECOND_FPS}. */
    public static boolean sustainedLow(int[] window) {
        if (window == null || window.length < WINDOW_SECONDS) return false;
        long sum = 0;
        int low = 0;
        for (int fps : window) {
            sum += fps;
            if (fps < LOW_SECOND_FPS) low++;
        }
        return sum / (double) window.length < LOW_AVERAGE_FPS && low >= window.length * 3 / 4;
    }

    /** The whole decision: low frames, a view distance worth lowering, no frame cap below 60, quiet period over. */
    public static boolean shouldNotify(boolean sustainedLow, int renderDistance, int framerateLimit,
                                       boolean muted, long nowMillis, long lastNoticeMillis) {
        if (!sustainedLow || muted) return false;
        if (renderDistance <= LEAN_RENDER_DISTANCE) return false;
        if (framerateLimit < 60) return false;
        return lastNoticeMillis <= 0 || nowMillis - lastNoticeMillis >= NOTICE_INTERVAL_MILLIS
                || nowMillis < lastNoticeMillis;
    }

    public static synchronized void record(int fps) {
        samples[next] = Math.max(0, fps);
        next = (next + 1) % WINDOW_SECONDS;
        if (count < WINDOW_SECONDS) count++;
    }

    public static synchronized void reset() {
        count = 0;
        next = 0;
    }

    /** The recorded window, or null until it is full. */
    public static synchronized int[] window() {
        if (count < WINDOW_SECONDS) return null;
        return samples.clone();
    }

    public static int average(int[] window) {
        if (window == null || window.length == 0) return 0;
        long sum = 0;
        for (int fps : window) sum += fps;
        return (int) Math.round(sum / (double) window.length);
    }
}
