package name.vantaclient.api;

import name.vantaclient.api.feature.FeatureDescriptor;
import name.vantaclient.api.hud.HudRegistry;
import name.vantaclient.api.hud.RegisteredHud;
import name.vantaclient.api.feature.FeatureRegistry;

import java.util.List;
import java.util.regex.Pattern;
import java.util.Objects;

/** Public registration entry point for third-party settings and HUD integrations. */
public final class VantaClientApi {
    public static final int API_VERSION = 1;
    private static final ApiRegistry CORE = new ApiRegistry();
    private static final HudRegistry HUDS = new HudRegistry();
    private VantaClientApi() {}

    /** Registers one integration. Duplicate mod ids are rejected, never overwritten. */
    public static void registerMod(ModDescriptor descriptor) { CORE.registerMod(descriptor); }

    /** The shared feature registry. Prefer the helpers below; read it through snapshots. */
    public static FeatureRegistry features() { return CORE.features(); }

    /**
     * Registers one more feature for an already registered mod. The feature must be owned by
     * {@code modId}; duplicate keys are rejected.
     */
    public static void registerFeature(String modId, FeatureDescriptor feature) {
        CORE.registerFeature(modId, feature);
    }

    /** Removes one feature of a mod. */
    public static boolean unregisterFeature(String modId, String featureId) {
        return CORE.unregisterFeature(modId, featureId);
    }

    /** Removes a mod and all of its features. */
    public static boolean unregisterMod(String modId) { return CORE.unregisterMod(modId); }

    /** Immutable, deterministic snapshot of every registered feature. */
    public static List<FeatureDescriptor> getRegisteredFeatures() { return CORE.features().snapshot(); }

    /** Returns an immutable snapshot in deterministic mod-id order. */
    public static List<ModDescriptor> getRegisteredMods() { return CORE.mods(); }

    /**
     * Registers a HUD element for a loaded mod. Element IDs are unique per mod;
     * duplicate registrations fail rather than silently replacing an existing HUD.
     */
    public static void registerHud(String modId, name.vantaclient.api.hud.VantaHudElement element) {
        HUDS.register(modId, element);
    }

    /** Removes one previously registered HUD element. */
    public static void unregisterHud(String modId, String elementId) { HUDS.unregister(modId, elementId); }

    /** Removes all HUD elements contributed by a mod. */
    public static void unregisterHuds(String modId) { HUDS.unregisterAll(modId); }

    /** Monotonic revision for efficient client-thread synchronization of the HUD registry. */
    public static long getHudRegistryRevision() { return HUDS.revision(); }

    /** Returns an immutable, deterministic snapshot of all registered HUD elements. */
    public static List<RegisteredHud> getRegisteredHuds() { return HUDS.snapshot(); }

    private static String requireId(String value, String field) {
        return ApiRegistry.requireId(value, field);
    }
}
