package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;

final class PolydiumIntegration {
    private PolydiumIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("polydium")) return null;
        try {
            Class<?> configClass = Class.forName("org.polyfrost.polydium.client.PolydiumConfig");
            Object config = IntegrationReflection.staticField(configClass, "INSTANCE");
            IntegrationReflection.invoke(config, "preload");
            Object tree = IntegrationReflection.invoke(config, "getTree");
            Class<?> togglesClass = Class.forName("org.polyfrost.polydium.client.PolydiumToggles");

            ModDescriptor.Builder descriptor = ModDescriptor.builder("polydium", "Polydium")
                    .description("Polydium rendering and performance feature toggles.")
                    .version(IntegrationReflection.version("polydium"));

            for (Field field : togglesClass.getFields()) {
                if (field.getType() != boolean.class) continue;
                Annotation switchAnnotation = findSwitch(field);
                if (switchAnnotation == null) continue;
                String title = annotationString(switchAnnotation, "title", IntegrationReflection.humanize(field.getName()));
                String description = annotationString(switchAnnotation, "description", "Polydium performance feature.");
                Object property = IntegrationReflection.invoke(tree, "getProp", field.getName());
                if (property == null) continue;
                Object metadataDefault = IntegrationReflection.invoke(property, "getMetadata", "default");
                boolean defaultValue = metadataDefault instanceof Boolean b ? b : field.getBoolean(null);
                String id = IntegrationReflection.snake(field.getName());

                descriptor.setting(SettingDefinition.bool(id, title, description, defaultValue,
                        () -> (Boolean) IntegrationReflection.invokeUnchecked(property, "get"),
                        value -> {
                            try {
                                IntegrationReflection.invoke(property, "setAs", value);
                                IntegrationReflection.save(config);
                            } catch (ReflectiveOperationException e) {
                                throw new IllegalStateException("Could not save Polydium setting " + field.getName(), e);
                            }
                        }));
            }
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static Annotation findSwitch(Field field) {
        for (Annotation annotation : field.getAnnotations()) {
            if (annotation.annotationType().getSimpleName().equals("Switch")) return annotation;
        }
        return null;
    }

    private static String annotationString(Annotation annotation, String method, String fallback) {
        try {
            Object value = annotation.annotationType().getMethod(method).invoke(annotation);
            return value instanceof String text && !text.isBlank() ? text : fallback;
        } catch (ReflectiveOperationException ignored) {
            return fallback;
        }
    }
}
