package name.vantaclient.api;

import name.vantaclient.api.runtime.VantaModule;

/**
 * Implement this interface to contribute native settings to Vanta Client.
 *
 * Register the implementation as a Fabric entrypoint named {@code vanta} in
 * the integrating mod's fabric.mod.json. Vanta discovers these entrypoints
 * after normal client initialization, so the returned descriptor can bind
 * directly to the mod's initialized configuration model.
 */
@FunctionalInterface
public interface VantaClientIntegration {
    /**
     * Creates the settings descriptor for the declaring Fabric mod.
     * The descriptor ID must exactly match that mod's Fabric mod ID.
     */
    ModDescriptor createDescriptor();

    /**
     * Creates an optional Vanta-managed module. The module ID must match the
     * declaring Fabric mod ID. Return null when the integration only contributes
     * settings and HUD elements.
     */
    default VantaModule createModule() { return null; }

    /** Register optional HUD elements after the settings descriptor has been accepted. */
    default void registerHudElements() {}
}
