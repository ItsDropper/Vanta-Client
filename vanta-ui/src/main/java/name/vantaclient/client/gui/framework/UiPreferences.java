package name.vantaclient.client.gui.framework;

import java.util.Objects;

/**
 * The few user settings the UI toolkit reads. Vanta Client installs the real source at startup,
 * so this module never depends on the client's configuration classes.
 */
public interface UiPreferences {
    /** Accent colour as ARGB. */
    int accent();

    boolean animations();

    /** Panel opacity from 0.0 to 1.0. */
    double panelOpacity();

    /** Whether the light colour scheme is active. */
    default boolean light() { return false; }

    /** Plays a short interface sound. The default does nothing; the client installs the real player. */
    default void playSound(UiSound sound) {}

    UiPreferences DEFAULTS = new UiPreferences() {
        @Override public int accent() { return 0xFF3B82F6; }
        @Override public boolean animations() { return true; }
        @Override public double panelOpacity() { return 0.85; }
    };

    static UiPreferences get() {
        return Holder.current;
    }

    static void install(UiPreferences preferences) {
        Holder.current = Objects.requireNonNull(preferences, "preferences");
    }

    final class Holder {
        private static volatile UiPreferences current = DEFAULTS;

        private Holder() {}
    }
}
