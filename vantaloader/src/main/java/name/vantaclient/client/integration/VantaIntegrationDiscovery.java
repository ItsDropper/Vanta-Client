package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.VantaClientIntegration;
import name.vantaclient.api.runtime.ModuleRegistration;
import name.vantaclient.api.runtime.ModuleSnapshot;
import name.vantaclient.api.runtime.VantaModule;
import net.fabricmc.loader.api.FabricLoader;

/** Discovers native Vanta settings and HUD providers declared by installed Fabric mods. */
public final class VantaIntegrationDiscovery {
    private static boolean discovered;

    private VantaIntegrationDiscovery() {}

    /**
     * Runs once after client entrypoints have initialized. Providers are isolated:
     * one broken integration must not prevent other mods from contributing settings.
     */
    public static synchronized void discover() {
        if (discovered) return;
        discovered = true;

        for (var container : FabricLoader.getInstance()
                .getEntrypointContainers("vanta", VantaClientIntegration.class)) {
            String modId = container.getProvider().getMetadata().getId();
            if (modId.equals("dropperutils")) continue;
            try {
                VantaClientIntegration integration = container.getEntrypoint();
                ModDescriptor descriptor = integration.createDescriptor();
                if (descriptor == null) {
                    throw new IllegalStateException("Integration returned a null descriptor");
                }
                if (!modId.equals(descriptor.id())) {
                    throw new IllegalArgumentException("Descriptor id '" + descriptor.id()
                            + "' does not match declaring mod id '" + modId + "'");
                }
                VantaModule module = integration.createModule();
                if (module == null) {
                    VantaClientApi.registerMod(descriptor);
                    registerHudElements(integration, modId);
                } else {
                    if (!modId.equals(module.id())) {
                        throw new IllegalArgumentException("Module id '" + module.id()
                                + "' does not match declaring mod id '" + modId + "'");
                    }
                    VantaModule managedModule = new VantaModule() {
                        @Override public String id() { return module.id(); }
                        @Override public java.util.Set<String> dependencies() {
                            return module.dependencies();
                        }
                        @Override public void onLoad(name.vantaclient.api.runtime.ModuleContext context)
                                throws Exception {
                            VantaClientApi.registerMod(descriptor);
                            context.register(new ModuleRegistration() {
                                @Override public void close() {
                                    VantaClientApi.unregisterHuds(modId);
                                    VantaClientApi.unregisterMod(modId);
                                }
                            });
                            module.onLoad(context);
                            context.register(new ModuleRegistration() {
                                @Override public void activate() {
                                    integration.registerHudElements();
                                }
                                @Override public void close() {
                                    VantaClientApi.unregisterHuds(modId);
                                }
                            });
                        }
                        @Override public void onUnload(name.vantaclient.api.runtime.ModuleContext context)
                                throws Exception {
                            module.onUnload(context);
                        }
                    };
                    VantaClientApi.modules().load(managedModule).whenComplete((snapshot, failure) -> {
                        if (failure != null) {
                            System.err.println("[Vanta Client] Managed module activation failed for "
                                    + modId + ": " + safeMessage(failure));
                        }
                    });
                }
            } catch (RuntimeException | LinkageError exception) {
                System.err.println("[Vanta Client] Integration discovery failed for "
                        + modId + ": " + safeMessage(exception));
            }
        }
    }

    private static void registerHudElements(VantaClientIntegration integration, String modId) {
        try {
            integration.registerHudElements();
        } catch (RuntimeException | LinkageError hudException) {
            System.err.println("[Vanta Client] HUD registration failed for "
                    + modId + ": " + safeMessage(hudException));
        }
    }

    private static String safeMessage(Throwable throwable) {
        String message = throwable.getMessage();
        if (message == null || message.isBlank()) return throwable.getClass().getSimpleName();
        return message.length() > 180 ? message.substring(0, 180) : message;
    }
}
