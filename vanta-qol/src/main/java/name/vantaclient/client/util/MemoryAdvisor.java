package name.vantaclient.client.util;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Watches the game's memory use and says whether the amount of RAM given to Minecraft fits the way it
 * is being played. The verdict comes from three measurements over one-minute windows: how much of the
 * heap stays in use even after garbage collection (the live set), how much wall time the garbage
 * collector took, and how much memory the whole computer has free.
 */
public final class MemoryAdvisor {
    public enum Kind {
        /** Nothing to change. */
        HEALTHY,
        /** Minecraft is short of heap and the computer can give it more. */
        RAISE_HEAP,
        /** Minecraft has far more heap than it uses. */
        LOWER_HEAP,
        /** The whole computer is nearly out of free memory. */
        FREE_SYSTEM_MEMORY,
        /** Minecraft is short of heap but the computer has nothing more to give. */
        LOWER_DEMAND
    }

    /** One window of measurements. System values are 0 when the platform does not report them. */
    public record Reading(long maxHeapMb, long liveSetMb, double gcShare, long systemTotalMb, long systemFreeMb) {}

    /** A verdict and, when it suggests a new allocation, that allocation in megabytes (otherwise 0). */
    public record Advice(Kind kind, int recommendedHeapMb) {}

    public static final long WINDOW_MILLIS = 60_000L;
    public static final long NOTICE_INTERVAL_MILLIS = 2L * 24L * 60L * 60L * 1000L;
    /** Windows in a row that must agree before the player is told anything. */
    public static final int WINDOWS_BEFORE_NOTICE = 2;

    private static final int GB = 1024;
    private static final int MIN_HEAP_MB = 2 * GB;
    private static final int MAX_USEFUL_HEAP_MB = 16 * GB;

    private static final Object LOCK = new Object();
    private static long windowStart;
    private static long gcMillisAtStart;
    private static long minUsedMb = Long.MAX_VALUE;
    private static int badWindows;
    private static Reading lastReading;
    private static Advice latest = new Advice(Kind.HEALTHY, 0);

    private MemoryAdvisor() {}

    // ------------------------------------------------------------------ the decision (pure)

    /** The largest heap worth offering: 60% of the computer's memory in whole gigabytes, between 2 and 16 GB. */
    public static int safeHeapMb(long systemTotalMb) {
        if (systemTotalMb <= 0) return MAX_USEFUL_HEAP_MB;
        long sixty = systemTotalMb * 60L / 100L;
        long whole = sixty / GB * GB;
        return (int) Math.max(MIN_HEAP_MB, Math.min(MAX_USEFUL_HEAP_MB, whole));
    }

    private static int roundUpToGb(double megabytes) {
        return (int) (Math.ceil(megabytes / GB) * GB);
    }

    public static Advice evaluate(Reading r) {
        if (r == null || r.maxHeapMb() <= 0) return new Advice(Kind.HEALTHY, 0);
        double pressure = (double) r.liveSetMb() / r.maxHeapMb();
        int safe = safeHeapMb(r.systemTotalMb());
        boolean starved = pressure >= 0.80 || (r.gcShare() >= 0.08 && pressure >= 0.50);
        if (starved) {
            if (safe >= r.maxHeapMb() + 512) {
                int wanted = Math.max(roundUpToGb(r.liveSetMb() * 2.2), roundUpToGb(r.maxHeapMb() + 1));
                return new Advice(Kind.RAISE_HEAP, Math.min(safe, wanted));
            }
            return new Advice(Kind.LOWER_DEMAND, 0);
        }
        if (r.systemTotalMb() > 0 && r.systemFreeMb() > 0 && r.systemFreeMb() < GB) {
            return new Advice(Kind.FREE_SYSTEM_MEMORY, 0);
        }
        if (r.maxHeapMb() >= 12 * GB && pressure < 0.25 && r.gcShare() < 0.03) {
            int wanted = Math.max(6 * GB, roundUpToGb(r.liveSetMb() * 3.0));
            if (wanted < r.maxHeapMb()) return new Advice(Kind.LOWER_HEAP, wanted);
        }
        return new Advice(Kind.HEALTHY, 0);
    }

    /** True when a notice should be shown now. */
    public static boolean shouldNotify(Advice advice, int consecutiveWindows, boolean muted,
                                       long nowMillis, long lastNoticeMillis) {
        if (muted || advice == null || advice.kind() == Kind.HEALTHY) return false;
        if (consecutiveWindows < WINDOWS_BEFORE_NOTICE) return false;
        return lastNoticeMillis <= 0L || nowMillis - lastNoticeMillis >= NOTICE_INTERVAL_MILLIS
                || nowMillis < lastNoticeMillis;
    }

    public static String formatGb(long megabytes) {
        double gb = megabytes / (double) GB;
        return gb == Math.rint(gb) ? String.format(Locale.ROOT, "%.0f GB", gb)
                : String.format(Locale.ROOT, "%.1f GB", gb);
    }

    /** Short title for a verdict. */
    public static String title(Advice advice) {
        return switch (advice.kind()) {
            case HEALTHY -> "Memory looks healthy";
            case RAISE_HEAP -> "Give Minecraft more memory";
            case LOWER_HEAP -> "More memory than needed";
            case FREE_SYSTEM_MEMORY -> "Your computer is low on memory";
            case LOWER_DEMAND -> "Memory is running out";
        };
    }

    /** One or two plain sentences saying what was measured and what to do. */
    public static String message(Advice advice, Reading reading) {
        String max = reading == null ? "" : formatGb(reading.maxHeapMb());
        String live = reading == null ? "" : formatGb(Math.max(1, reading.liveSetMb()));
        return switch (advice.kind()) {
            case HEALTHY -> "Minecraft has enough memory for the way you are playing.";
            case RAISE_HEAP -> "Minecraft has " + max + " and keeps about " + live + " of it in use, which causes"
                    + " stutter. Set it to " + formatGb(advice.recommendedHeapMb()) + " in your launcher.";
            case LOWER_HEAP -> "Minecraft has " + max + " but only needs about " + live + ". "
                    + formatGb(advice.recommendedHeapMb()) + " is plenty and leaves memory for other programs.";
            case FREE_SYSTEM_MEMORY -> "Your computer has under 1 GB of free memory. Close other programs"
                    + " to avoid stutter.";
            case LOWER_DEMAND -> "Minecraft needs more than " + max + " but this computer has no spare memory."
                    + " Lower the render distance or remove heavy mods.";
        };
    }

    // ------------------------------------------------------------------ sampling

    /** Call about once a second. Completes a window every {@link #WINDOW_MILLIS}. */
    public static void sample(long nowMillis) {
        Runtime runtime = Runtime.getRuntime();
        long usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
        synchronized (LOCK) {
            if (windowStart == 0L) {
                windowStart = nowMillis;
                gcMillisAtStart = gcMillis();
            }
            minUsedMb = Math.min(minUsedMb, usedMb);
            long elapsed = nowMillis - windowStart;
            if (elapsed < WINDOW_MILLIS) return;
            double share = elapsed <= 0 ? 0.0 : Math.max(0.0, (gcMillis() - gcMillisAtStart) / (double) elapsed);
            long[] system = systemMemoryMb();
            Reading reading = new Reading(runtime.maxMemory() / (1024L * 1024L), minUsedMb, share,
                    system[0], system[1]);
            Advice advice = evaluate(reading);
            badWindows = advice.kind() == Kind.HEALTHY ? 0 : badWindows + 1;
            lastReading = reading;
            latest = advice;
            windowStart = nowMillis;
            gcMillisAtStart = gcMillis();
            minUsedMb = Long.MAX_VALUE;
        }
    }

    public static Advice latestAdvice() {
        synchronized (LOCK) {
            return latest;
        }
    }

    /** The most recent finished window, or null during the first minute of a session. */
    public static Reading latestReading() {
        synchronized (LOCK) {
            return lastReading;
        }
    }

    public static int consecutiveBadWindows() {
        synchronized (LOCK) {
            return badWindows;
        }
    }

    /** Current heap figures for display; not a verdict. */
    public static long[] heapNowMb() {
        Runtime runtime = Runtime.getRuntime();
        return new long[] {(runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L),
                runtime.maxMemory() / (1024L * 1024L)};
    }

    /** Total and free physical memory in megabytes, or zeros when the platform does not say. */
    public static long[] systemMemoryMb() {
        long[] result = new long[2];
        try {
            Object bean = ManagementFactory.getOperatingSystemMXBean();
            Class<?> type = Class.forName("com.sun.management.OperatingSystemMXBean");
            if (!type.isInstance(bean)) return result;
            Method total = type.getMethod("getTotalMemorySize");
            Method free = type.getMethod("getFreeMemorySize");
            result[0] = ((Number) total.invoke(bean)).longValue() / (1024L * 1024L);
            result[1] = ((Number) free.invoke(bean)).longValue() / (1024L * 1024L);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            result[0] = 0L;
            result[1] = 0L;
        }
        return result;
    }

    private static long gcMillis() {
        long total = 0L;
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            long time = bean.getCollectionTime();
            if (time > 0) total += time;
        }
        return total;
    }

    /** Test hook: forgets all windows. */
    public static void resetForTests() {
        synchronized (LOCK) {
            windowStart = 0L;
            minUsedMb = Long.MAX_VALUE;
            badWindows = 0;
            lastReading = null;
            latest = new Advice(Kind.HEALTHY, 0);
        }
    }
}
