package name.vantaclient.client.replay;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Compresses and writes segments on one background thread. The backlog is counted in bytes and
 * capped: past the cap, {@link #write} refuses so the recorder can restart from a fresh snapshot.
 */
final class SegmentWriter {
    private static final long MAX_BACKLOG = 192L * 1024 * 1024;

    private final ExecutorService thread = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Vanta replay writer");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private final AtomicLong backlog = new AtomicLong();
    private final ConcurrentLinkedQueue<String> errors = new ConcurrentLinkedQueue<>();
    private DataOutputStream out; // writer thread only

    void open(Path file) {
        run(() -> {
            closeCurrent();
            out = ReplayFiles.openSegment(file);
        });
    }

    boolean write(ReplayFiles.Frame frame) {
        int size = frame.data().length + 64;
        if (!frame.snapshot() && backlog.get() + size > MAX_BACKLOG) return false;
        backlog.addAndGet(size);
        run(() -> {
            try {
                if (out != null) ReplayFiles.writeFrame(out, frame);
            } finally {
                backlog.addAndGet(-size);
            }
        });
        return true;
    }

    /** Pushes what is written so far to disk, so a crash loses at most a few seconds. */
    void flush() {
        run(() -> {
            if (out != null) out.flush();
        });
    }

    /** Runs {@code task} after everything queued before it. */
    void run(IoTask task) {
        thread.execute(() -> {
            try {
                task.run();
            } catch (IOException | RuntimeException failure) {
                errors.add(String.valueOf(failure.getMessage()));
            }
        });
    }

    String pollError() {
        return errors.poll();
    }

    void closeSegment() {
        run(this::closeCurrent);
    }

    private void closeCurrent() throws IOException {
        if (out == null) return;
        DataOutputStream closing = out;
        out = null;
        closing.close();
    }

    void shutdown() {
        closeSegment();
        thread.shutdown();
        try {
            if (!thread.awaitTermination(10, TimeUnit.SECONDS)) errors.add("Replay writer did not finish");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    interface IoTask {
        void run() throws IOException;
    }
}
