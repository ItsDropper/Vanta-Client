package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.feature.FeatureDescriptor;

/** Exposes the built-in feature set through the same API used by addons. */
public final class BuiltInIntegration {
    private BuiltInIntegration() {
    }

    public static void register() {
        ModDescriptor.Builder descriptor = ModDescriptor.builder(
                BuiltInFeatures.OWNER,
                "Vanta Client"
        ).description("Built-in Vanta Client features");
        for (FeatureDescriptor feature : BuiltInFeatures.create()) {
            descriptor.feature(feature);
        }
        VantaClientApi.registerMod(descriptor.build());
    }
}
