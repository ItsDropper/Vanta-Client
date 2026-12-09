package name.vantaclient.api;

import name.vantaclient.api.feature.FeatureDescriptor;
import name.vantaclient.api.feature.FeatureRegistry;
import name.vantaclient.api.runtime.ModuleRuntime;

import java.util.List;
import java.util.regex.Pattern;
import java.util.concurrent.atomic.AtomicLong;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;

/** Public registration entry point for third-party settings and HUD integrations. */
public final class VantaClientApi {
    public static final int API_VERSION = 1;
    private static final ApiRegistry CORE = new ApiRegistry();
    private static final ConcurrentMap<String, RegisteredHud> HUDS = new ConcurrentHashMap<>();
    private static final AtomicLong HUD_REVISION = new AtomicLong();
    private static volatile ModuleRuntime MODULE_RUNTIME;
    private VantaClientApi() {}

    /**
     * Installs the client-owned module runtime once. Vanta calls this before
     * discovering third-party Vanta entrypoints. The executor must dispatch
     * lifecycle callbacks onto the Minecraft client thread.
     */
    public static void initializeModuleRuntime(Executor clientExecutor) {
        Objects.requireNonNull(clientExecutor, "clientExecutor");
        synchronized (VantaClientApi.class) {
            if (MODULE_RUNTIME == null) MODULE_RUNTIME = new ModuleRuntime(clientExecutor);
        }
    }

    /** Returns the shared runtime after Vanta has completed client bootstrap. */
    public static ModuleRuntime modules() {
        ModuleRuntime runtime = MODULE_RUNTIME;
        if (runtime == null) {
            throw new IllegalStateException("Vanta module runtime is available after client bootstrap");
        }
        return runtime;
    }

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
        Objects.requireNonNull(element, "element");
        String owner = requireId(modId, "modId");
        String elementId = requireId(element.id(), "element id");
        if (element.displayName() == null || element.displayName().isBlank()) {
            throw new IllegalArgumentException("HUD display name must not be blank");
        }
        String key = owner + ":" + elementId;
        RegisteredHud registration = new RegisteredHud(owner, element);
        if (HUDS.putIfAbsent(key, registration) != null) {
            throw new IllegalArgumentException("A Vanta HUD is already registered: " + key);
        }
        HUD_REVISION.incrementAndGet();
    }

    /** Removes one previously registered HUD element. */
    public static void unregisterHud(String modId, String elementId) {
        if (HUDS.remove(requireId(modId, "modId") + ":" + requireId(elementId, "elementId")) != null) {
            HUD_REVISION.incrementAndGet();
        }
    }

    /** Removes all HUD elements contributed by a mod. */
    public static void unregisterHuds(String modId) {
        String prefix = requireId(modId, "modId") + ":";
        if (HUDS.keySet().removeIf(key -> key.startsWith(prefix))) {
            HUD_REVISION.incrementAndGet();
        }
    }

    /** Monotonic revision for efficient client-thread synchronization of the HUD registry. */
    public static long getHudRegistryRevision() { return HUD_REVISION.get(); }

    /** Returns an immutable, deterministic snapshot of all registered HUD elements. */
    public static List<RegisteredHud> getRegisteredHuds() {
        return HUDS.values().stream()
                .sorted(java.util.Comparator.comparing(RegisteredHud::modId)
                        .thenComparing(registration -> registration.element().id()))
                .toList();
    }

    private static String requireId(String value, String field) {
        return ApiRegistry.requireId(value, field);
    }
}
