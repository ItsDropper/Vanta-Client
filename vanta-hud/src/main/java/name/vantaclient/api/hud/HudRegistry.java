package name.vantaclient.api.hud;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/** Thread-safe registry of HUD elements contributed by mods, keyed by {@code modId:elementId}. */
public final class HudRegistry {
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,63}");

    private final ConcurrentMap<String, RegisteredHud> huds = new ConcurrentHashMap<>();
    private final AtomicLong revision = new AtomicLong();

    /** Element IDs are unique per mod; duplicates fail rather than replacing an existing HUD. */
    public void register(String modId, VantaHudElement element) {
        Objects.requireNonNull(element, "element");
        String owner = requireId(modId, "modId");
        String elementId = requireId(element.id(), "element id");
        if (element.displayName() == null || element.displayName().isBlank()) {
            throw new IllegalArgumentException("HUD display name must not be blank");
        }
        String key = owner + ":" + elementId;
        if (huds.putIfAbsent(key, new RegisteredHud(owner, element)) != null) {
            throw new IllegalArgumentException("A Vanta HUD is already registered: " + key);
        }
        revision.incrementAndGet();
    }

    public void unregister(String modId, String elementId) {
        if (huds.remove(requireId(modId, "modId") + ":" + requireId(elementId, "elementId")) != null) {
            revision.incrementAndGet();
        }
    }

    public void unregisterAll(String modId) {
        String prefix = requireId(modId, "modId") + ":";
        if (huds.keySet().removeIf(key -> key.startsWith(prefix))) revision.incrementAndGet();
    }

    /** Monotonic change counter for cheap client-thread polling. */
    public long revision() { return revision.get(); }

    /** Immutable snapshot in deterministic order. */
    public List<RegisteredHud> snapshot() {
        return huds.values().stream()
                .sorted(Comparator.comparing(RegisteredHud::modId)
                        .thenComparing(registration -> registration.element().id()))
                .toList();
    }

    private static String requireId(String value, String field) {
        if (value == null || !ID_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid " + field + ": " + value);
        }
        return value;
    }
}
