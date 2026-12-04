package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

final class LithiumIntegration {
    private LithiumIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("lithium")) return null;
        try {
            Class<?> configClass = Class.forName("net.caffeinemc.mods.lithium.common.config.LithiumConfig", false,
                    LithiumIntegration.class.getClassLoader());
            Properties defaults = loadDefaults(configClass);
            List<String> keys = new ArrayList<>(defaults.stringPropertyNames());
            keys.sort(Comparator.naturalOrder());

            ModDescriptor.Builder descriptor = ModDescriptor.builder("lithium", "Lithium")
                    .description("Lithium mixin and optimization rules. Changes are saved to lithium.properties and require a game restart.")
                    .version(IntegrationReflection.version("lithium"));

            for (String key : keys) {
                if (key.length() > 64 || !key.matches("[a-z0-9][a-z0-9_.-]{0,63}")) continue;
                boolean defaultValue = Boolean.parseBoolean(defaults.getProperty(key, "false"));
                String label = IntegrationReflection.humanize(key.replaceFirst("^mixin\\.", ""));
                SettingDefinition<Boolean> setting = SettingDefinition.bool(key, label,
                        "Lithium rule " + key + ". Takes effect after restarting Minecraft.",
                        defaultValue,
                        () -> readValue(key, defaultValue),
                        value -> writeValue(key, value));
                if (key.equals("mixin.experimental") || key.equals("mixin.debug")) {
                    setting = setting.advanced();
                }
                descriptor.setting(setting);
            }
            return descriptor.build();
        } catch (ReflectiveOperationException | java.io.IOException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static Properties loadDefaults(Class<?> configClass) throws java.io.IOException {
        Properties defaults = new Properties();
        try (InputStream stream = configClass.getResourceAsStream(
                "/assets/lithium/lithium-mixin-config-default.properties")) {
            if (stream == null) throw new IllegalStateException("Lithium default options resource is missing");
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.ISO_8859_1)) {
                defaults.load(reader);
            }
        }
        return defaults;
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("lithium.properties");
    }

    private static boolean readValue(String key, boolean defaultValue) {
        Properties properties = new Properties();
        Path path = configPath();
        if (Files.exists(path)) {
            try (var reader = Files.newBufferedReader(path, StandardCharsets.ISO_8859_1)) {
                properties.load(reader);
            } catch (java.io.IOException e) {
                throw new IllegalStateException("Could not read Lithium configuration", e);
            }
        }
        return Boolean.parseBoolean(properties.getProperty(key, Boolean.toString(defaultValue)));
    }

    private static void writeValue(String key, boolean value) {
        Properties properties = new Properties();
        Path path = configPath();
        try {
            if (Files.exists(path)) {
                try (var reader = Files.newBufferedReader(path, StandardCharsets.ISO_8859_1)) {
                    properties.load(reader);
                }
            }
            properties.setProperty(key, Boolean.toString(value));
            Files.createDirectories(path.getParent());
            try (var writer = Files.newBufferedWriter(path, StandardCharsets.ISO_8859_1)) {
                properties.store(writer, "Lithium configuration. Changes take effect after restart.");
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not save Lithium configuration", e);
        }
    }
}
