package name.vantaclient.api.runtime;

import java.util.Set;

/**
 * A Vanta-managed module. This cooperative lifecycle contract is not a
 * replacement for Fabric Loader's startup mod discovery or entrypoint system.
 */
public interface VantaModule {
    /** Stable Fabric-style module identifier. */
    String id();

    /** Required Vanta-managed modules that must already be active. */
    default Set<String> dependencies() {
        return Set.of();
    }

    /**
     * Prepares module resources and adds every externally reachable resource
     * to the supplied context. Registrations become visible only after this
     * method returns successfully.
     */
    void onLoad(ModuleContext context) throws Exception;

    /** Called once when a successfully prepared module is being stopped. */
    default void onUnload(ModuleContext context) throws Exception {}
}
