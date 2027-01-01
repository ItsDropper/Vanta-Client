package name.vantaclient.client.util.media;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

/** Asks Windows what is playing on one background thread, so the game never waits on it. */
public final class NowPlayingService {
    public enum Command { PLAY_PAUSE, NEXT, PREVIOUS }

    private static final ConcurrentLinkedQueue<Command> COMMANDS = new ConcurrentLinkedQueue<>();
    private static volatile WindowsMedia.Track track;
    private static volatile byte[] artwork;
    private static volatile Thread thread;

    private NowPlayingService() {}

    public static WindowsMedia.Track track() { return track; }

    public static byte[] artwork() { return artwork; }

    public static void send(Command command) {
        COMMANDS.add(command);
        LockSupport.unpark(thread);
    }

    /** Called every tick; starts the thread the first time the module is switched on. */
    public static void tick(boolean enabled, BooleanSupplier stillEnabled) {
        if (!enabled || thread != null || !WindowsMedia.supported()) return;
        Thread started = new Thread(() -> run(stillEnabled), "Vanta now playing");
        started.setDaemon(true);
        thread = started;
        started.start();
    }

    private static void run(BooleanSupplier enabled) {
        try {
            WindowsMedia media = new WindowsMedia();
            String shown = "";
            int failures = 0;
            while (failures < 30) {
                if (enabled.getAsBoolean()) {
                    try {
                        for (Command command; (command = COMMANDS.poll()) != null; ) {
                            switch (command) {
                                case PLAY_PAUSE -> media.playPause();
                                case NEXT -> media.next();
                                case PREVIOUS -> media.previous();
                            }
                        }
                        WindowsMedia.Track current = media.current();
                        String key = current == null ? "" : current.app() + '\n' + current.title() + '\n' + current.artist();
                        if (!key.equals(shown)) {
                            artwork = current == null ? null : readArtwork(media);
                            shown = key;
                        }
                        track = current;
                        failures = 0;
                    } catch (RuntimeException e) {
                        // A player closing mid-request is normal; give up only if it never works.
                        failures++;
                        track = null;
                    }
                } else {
                    COMMANDS.clear();
                    track = null;
                    artwork = null;
                    shown = "";
                }
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(700));
            }
        } catch (RuntimeException | LinkageError e) {
            track = null;
        }
    }

    private static byte[] readArtwork(WindowsMedia media) {
        try {
            return media.artwork();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
