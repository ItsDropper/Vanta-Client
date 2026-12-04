package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

final class FullbrightIntegration {
    private FullbrightIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("fullbright")) return null;
        try {
            Class<?> config = Class.forName("de.greenman999.fullbright.FullbrightConfig");
            ModDescriptor.Builder descriptor = ModDescriptor.builder("fullbright", "Fullbright")
                    .description("The Fullbright Modrinth mod's toggle and brightness strength settings.")
                    .version(IntegrationReflection.version("fullbright"));

            descriptor.setting(SettingDefinition.bool("enabled", "Fullbright enabled",
                    "Toggle the Fullbright effect. This is the Fullbright mod, not Gamma Utils.",
                    false,
                    () -> {
                        try { return (Boolean) IntegrationReflection.invokeStatic(config, "isToggled"); }
                        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                    },
                    value -> {
                        try {
                            boolean current = (Boolean) IntegrationReflection.invokeStatic(config, "isToggled");
                            if (current != value) IntegrationReflection.invokeStatic(config, "toggle");
                        } catch (ReflectiveOperationException e) {
                            throw new IllegalStateException(e);
                        }
                    }));
            descriptor.setting(SettingDefinition.integer("strength", "Brightness strength",
                    "Fullbright strength, from 0 to 10.", 10, 0, 10,
                    () -> {
                        try { return ((Number) IntegrationReflection.invokeStatic(config, "getStrength")).intValue(); }
                        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                    },
                    value -> {
                        try { IntegrationReflection.invokeStatic(config, "setStrength", value); }
                        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                    }));
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }
}
