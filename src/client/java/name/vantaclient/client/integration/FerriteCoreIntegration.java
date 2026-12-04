package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Predicate;

final class FerriteCoreIntegration {
    private static final List<String> OPTION_FIELDS = List.of(
            "NEIGHBOR_LOOKUP", "PROPERTY_MAP", "DEDUP_BLOCKSTATE_CACHE",
            "DATACOMPONENTS", "THREADING_DETECTOR", "COMPACT_FAST_MAP"
    );

    private FerriteCoreIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("ferritecore")) return null;
        try {
            Class<?> owner = Class.forName("malte0811.ferritecore.mixin.config.FerriteConfig");
            Map<String, Object> options = loadOptions(owner);
            ModDescriptor.Builder descriptor = ModDescriptor.builder("ferritecore", "FerriteCore")
                    .description("FerriteCore memory optimizations. Changes require a game restart.")
                    .version(IntegrationReflection.version("ferritecore"));

            for (String fieldName : OPTION_FIELDS) {
                Object option = options.get(fieldName);
                if (option == null) continue;
                String name = (String) IntegrationReflection.invoke(option, "getName");
                String comment = (String) IntegrationReflection.invoke(option, "getComment");
                boolean defaultValue = (Boolean) IntegrationReflection.invoke(option, "getDefaultValue");
                String id = IntegrationReflection.snake(name);
                SettingDefinition<Boolean> setting = SettingDefinition.bool(id,
                        IntegrationReflection.humanize(name), comment + " Changes require a game restart.",
                        defaultValue,
                        () -> readEnabled(option),
                        value -> writeOption(owner, options, fieldName, value));
                if (fieldName.equals("PROPERTY_MAP")) {
                    setting = setting.visibleWhen(() -> readEnabled(options.get("NEIGHBOR_LOOKUP")));
                }
                if (fieldName.equals("THREADING_DETECTOR") || fieldName.equals("COMPACT_FAST_MAP")) {
                    setting = setting.advanced();
                }
                descriptor.setting(setting);
            }
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static Map<String, Object> loadOptions(Class<?> owner) throws ReflectiveOperationException {
        Map<String, Object> options = new LinkedHashMap<>();
        for (String fieldName : OPTION_FIELDS) {
            options.put(fieldName, IntegrationReflection.staticField(owner, fieldName));
        }
        return options;
    }

    private static boolean readEnabled(Object option) {
        try { return (Boolean) IntegrationReflection.invoke(option, "isEnabled"); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static void writeOption(Class<?> owner, Map<String, Object> options,
            String fieldName, boolean value) {
        try {
            Map<String, Boolean> fileValues = readFileValues(options);
            Object selected = options.get(fieldName);
            String selectedName = (String) IntegrationReflection.invoke(selected, "getName");
            fileValues.put(selectedName, value);

            String neighborName = (String) IntegrationReflection.invoke(options.get("NEIGHBOR_LOOKUP"), "getName");
            String propertyName = (String) IntegrationReflection.invoke(options.get("PROPERTY_MAP"), "getName");
            if (fieldName.equals("NEIGHBOR_LOOKUP") && !value && fileValues.getOrDefault(propertyName, false)) {
                throw new IllegalArgumentException("Replace the property map must be disabled before neighbor lookup can be disabled.");
            }
            if (fieldName.equals("PROPERTY_MAP") && value && !fileValues.getOrDefault(neighborName, false)) {
                throw new IllegalArgumentException("Replace neighbor lookup must be enabled first.");
            }

            Predicate<String> values = key -> fileValues.getOrDefault(key, false);
            IntegrationReflection.invoke(selected, "set", values);
            writeNativeConfig(options, fileValues);
        } catch (ReflectiveOperationException | java.io.IOException e) {
            throw new IllegalStateException("Could not update FerriteCore configuration", e);
        }
    }

    private static Map<String, Boolean> readFileValues(Map<String, Object> options) throws java.io.IOException,
            ReflectiveOperationException {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("ferritecore.mixin.properties");
        Properties properties = new Properties();
        if (Files.exists(path)) {
            try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        }
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (Object option : options.values()) {
            String name = (String) IntegrationReflection.invoke(option, "getName");
            boolean defaultValue = (Boolean) IntegrationReflection.invoke(option, "getDefaultValue");
            values.put(name, Boolean.parseBoolean(properties.getProperty(name, Boolean.toString(defaultValue))));
        }
        return values;
    }

    private static void writeNativeConfig(Map<String, Object> options, Map<String, Boolean> values)
            throws java.io.IOException, ReflectiveOperationException {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("ferritecore.mixin.properties");
        Files.createDirectories(path.getParent());
        List<String> lines = new ArrayList<>();
        for (Object option : options.values()) {
            String comment = (String) IntegrationReflection.invoke(option, "getComment");
            String name = (String) IntegrationReflection.invoke(option, "getName");
            lines.add("# " + comment);
            lines.add(name + " = " + values.getOrDefault(name, false));
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
    }
}
