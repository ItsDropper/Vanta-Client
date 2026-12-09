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
     * Runs third-party entrypoints after client initialization. Sodium's config model is
     * initialized separately, so its adapter is retried until the live model becomes available.
     */
    public static synchronized void discover() {
        if (!discovered) {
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

        discoverSodium();
        discoverIris();
        discoverEntityCulling();
        discoverImmediatelyFast();
        discoverZoomify();
        discoverAmbience();
        discoverBetterBlockEntities();
        discoverBetterPingDisplay();
        discoverBetterHurtCam();
        discoverCommandKeys();
        discoverCubesWithoutBorders();
        discoverFerriteCore();
        discoverFullbright();
        discoverLithium();
        discoverNvidium();
        discoverPolyBlur();
        discoverPolydium();
        discoverTotemTweaks();
        discoverVoxy();
        discoverVoxyWorldGenV2();
    }

    private static void registerHudElements(VantaClientIntegration integration, String modId) {
        try {
            integration.registerHudElements();
        } catch (RuntimeException | LinkageError hudException) {
            System.err.println("[Vanta Client] HUD registration failed for "
                    + modId + ": " + safeMessage(hudException));
        }
    }

    private static void discoverSodium() {
        if (!FabricLoader.getInstance().isModLoaded("sodium")
                || VantaClientApi.getRegisteredMods().stream()
                        .anyMatch(descriptor -> descriptor.id().equals("sodium"))) {
            return;
        }
        try {
            ModDescriptor descriptor = SodiumIntegration.createDescriptor();
            if (descriptor != null) VantaClientApi.registerMod(descriptor);
        } catch (RuntimeException | LinkageError exception) {
            System.err.println("[Vanta Client] Sodium integration discovery failed: "
                    + safeMessage(exception));
        }
    }

    private static void discoverIris() {
        discoverOptional("iris", IrisIntegration::createDescriptor);
    }

    private static void discoverEntityCulling() {
        discoverOptional("entityculling", EntityCullingIntegration::createDescriptor);
    }


    private static void discoverImmediatelyFast() {
        discoverOptional("immediatelyfast", ImmediatelyFastIntegration::createDescriptor);
    }

    private static void discoverZoomify() {
        discoverOptional("zoomify", ZoomifyIntegration::createDescriptor);
    }

    private static void discoverAmbience() {
        discoverOptional("ambience", AmbienceIntegration::createDescriptor);
    }

    private static void discoverBetterBlockEntities() {
        discoverOptional("betterblockentities", BetterBlockEntitiesIntegration::createDescriptor);
    }

    private static void discoverBetterPingDisplay() {
        discoverOptional("betterpingdisplay", BetterPingDisplayIntegration::createDescriptor);
    }

    private static void discoverBetterHurtCam() {
        discoverOptional("betterhurtcam", BetterHurtCamIntegration::createDescriptor);
    }

    private static void discoverCommandKeys() {
        discoverOptional("commandkeys", CommandKeysIntegration::createDescriptor);
    }

    private static void discoverCubesWithoutBorders() {
        discoverOptional("cwb", CubesWithoutBordersIntegration::createDescriptor);
    }

    private static void discoverFerriteCore() {
        discoverOptional("ferritecore", FerriteCoreIntegration::createDescriptor);
    }

    private static void discoverFullbright() {
        discoverOptional("fullbright", FullbrightIntegration::createDescriptor);
    }

    private static void discoverLithium() {
        discoverOptional("lithium", LithiumIntegration::createDescriptor);
    }

    private static void discoverNvidium() {
        discoverOptional("nvidium", NvidiumIntegration::createDescriptor);
    }

    private static void discoverPolyBlur() {
        discoverOptional("polyblur", PolyBlurIntegration::createDescriptor);
    }

    private static void discoverPolydium() {
        discoverOptional("polydium", PolydiumIntegration::createDescriptor);
    }

    private static void discoverTotemTweaks() {
        discoverOptional("totemtweaks", TotemTweaksIntegration::createDescriptor);
    }

    private static void discoverVoxy() {
        discoverOptional("voxy", VoxyIntegration::createDescriptor);
    }

    private static void discoverVoxyWorldGenV2() {
        discoverOptional("voxyworldgenv2", VoxyWorldGenV2Integration::createDescriptor);
    }

    private static void discoverOptional(String modId,
            java.util.function.Supplier<ModDescriptor> factory) {
        if (!FabricLoader.getInstance().isModLoaded(modId)
                || VantaClientApi.getRegisteredMods().stream()
                        .anyMatch(descriptor -> descriptor.id().equals(modId))) {
            return;
        }
        try {
            ModDescriptor descriptor = factory.get();
            if (descriptor != null) VantaClientApi.registerMod(descriptor);
        } catch (RuntimeException | LinkageError exception) {
            System.err.println("[Vanta Client] " + modId + " integration discovery failed: "
                    + safeMessage(exception));
        }
    }

    private static String safeMessage(Throwable throwable) {
        String message = throwable.getMessage();
        if (message == null || message.isBlank()) return throwable.getClass().getSimpleName();
        return message.length() > 180 ? message.substring(0, 180) : message;
    }
}
