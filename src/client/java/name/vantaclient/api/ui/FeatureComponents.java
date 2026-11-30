package name.vantaclient.api.ui;

import name.vantaclient.client.gui.framework.VantaUiNode;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of custom UI components that a feature can show on its settings page. A feature lists
 * component ids with {@code FeatureDescriptor.Builder.component(id)}; the mod registers a factory
 * for each id here. Factories run on the client thread whenever the page is built.
 */
public final class FeatureComponents {
    /** Layout information handed to a factory. */
    public record Context(int contentWidth, Runnable rebuild) {}

    @FunctionalInterface
    public interface Factory {
        VantaUiNode create(Context context);
    }

    private static final Map<String, Factory> FACTORIES = new ConcurrentHashMap<>();

    private FeatureComponents() {}

    /** Registers a factory. Duplicate keys are rejected. */
    public static void register(String ownerModId, String componentId, Factory factory) {
        Objects.requireNonNull(factory, "factory");
        if (FACTORIES.putIfAbsent(key(ownerModId, componentId), factory) != null)
            throw new IllegalArgumentException("A component is already registered: " + key(ownerModId, componentId));
    }

    public static boolean unregister(String ownerModId, String componentId) {
        return FACTORIES.remove(key(ownerModId, componentId)) != null;
    }

    /** Builds the component, or returns {@code null} when no factory is registered. */
    public static VantaUiNode create(String ownerModId, String componentId, Context context) {
        Factory factory = FACTORIES.get(key(ownerModId, componentId));
        return factory == null ? null : factory.create(context);
    }

    private static String key(String owner, String component) {
        return Objects.requireNonNull(owner, "ownerModId") + ":" + Objects.requireNonNull(component, "componentId");
    }
}
