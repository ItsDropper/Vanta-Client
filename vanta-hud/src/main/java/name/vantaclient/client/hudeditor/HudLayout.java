package name.vantaclient.client.hudeditor;

import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Where the editor engine reads the current HUD elements from. The owner of the element list
 * (Vanta Client's HUD manager) installs itself once at startup, so this module never depends on it.
 */
public final class HudLayout {
    private static volatile Supplier<List<HudElement>> elements = List::of;
    private static volatile LongSupplier revision = () -> 0L;

    private HudLayout() {
    }

    public static void install(Supplier<List<HudElement>> elementSource, LongSupplier revisionSource) {
        elements = Objects.requireNonNull(elementSource, "elementSource");
        revision = Objects.requireNonNull(revisionSource, "revisionSource");
    }

    public static List<HudElement> elements() { return elements.get(); }

    /** Advances whenever element sizes or visibility may have changed. */
    public static long revision() { return revision.getAsLong(); }
}
