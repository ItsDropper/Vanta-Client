package name.vantaclient.api;

import name.vantaclient.api.feature.FeatureDescriptor;
import name.vantaclient.api.feature.FeatureRegistry;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Pattern;

/**
 * Minecraft-independent registry of integrations and their features. {@code VantaClientApi} in
 * the client delegates here; HUD elements stay in the client because they render with game types.
 */
public final class ApiRegistry {
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,63}");

    private final ConcurrentMap<String, ModDescriptor> mods = new ConcurrentHashMap<>();
    private final FeatureRegistry features = new FeatureRegistry();

    /**
     * Registers one integration together with its features. Duplicate mod ids are rejected, never
     * overwritten, and a rejected feature set leaves no trace of the mod.
     */
    public void registerMod(ModDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        if (mods.putIfAbsent(descriptor.id(), descriptor) != null)
            throw new IllegalArgumentException(
                    "A Vanta Client integration is already registered for mod id: " + descriptor.id());
        try {
            features.registerAll(descriptor.id(), descriptor.features());
        } catch (RuntimeException e) {
            mods.remove(descriptor.id(), descriptor);
            throw e;
        }
    }

    /** Registers one more feature for an already registered mod. */
    public void registerFeature(String modId, FeatureDescriptor feature) {
        Objects.requireNonNull(feature, "feature");
        String owner = requireId(modId, "modId");
        if (!mods.containsKey(owner))
            throw new IllegalStateException("Register mod '" + owner + "' before its features");
        features.registerAll(owner, List.of(feature));
    }

    public boolean unregisterFeature(String modId, String featureId) {
        return features.unregister(requireId(modId, "modId"), requireId(featureId, "featureId"));
    }

    /** Removes a mod and every feature it owns; returns whether the mod was registered. */
    public boolean unregisterMod(String modId) {
        String owner = requireId(modId, "modId");
        features.unregisterAll(owner);
        return mods.remove(owner) != null;
    }

    public FeatureRegistry features() { return features; }

    /** Immutable snapshot in deterministic mod-id order. */
    public List<ModDescriptor> mods() {
        return mods.values().stream().sorted(Comparator.comparing(ModDescriptor::id)).toList();
    }

    public static String requireId(String value, String field) {
        if (value == null || !ID_PATTERN.matcher(value).matches())
            throw new IllegalArgumentException("Invalid " + field + ": " + value);
        return value;
    }
}
