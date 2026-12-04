package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Optional bridge to Entity Culling's live Config object and native persistence method. */
final class EntityCullingIntegration {
    private static final String MOD_BASE = "dev.tr7zw.entityculling.EntityCullingModBase";

    private EntityCullingIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("entityculling")) return null;
        try {
            Class<?> base = Class.forName(MOD_BASE);
            Object instance = base.getField("instance").get(null);
            if (instance == null) return null;
            Field configField = base.getField("config");
            Object config = configField.get(instance);
            if (config == null) return null;

            ModDescriptor.Builder descriptor = ModDescriptor.builder("entityculling", "Entity Culling")
                    .description("Entity, block-entity and tick culling configuration.")
                    .version(FabricLoader.getInstance().getModContainer("entityculling")
                            .map(container -> container.getMetadata().getVersion().getFriendlyString())
                            .orElse(""));

            addBoolean(descriptor, instance, config, "renderNametagsThroughWalls",
                    "Render nametags through walls", "Keep entity nametags visible through occluding blocks.", true);
            addBoolean(descriptor, instance, config, "tickCulling",
                    "Tick culling", "Skip ticking entities that are not currently visible.", true);
            addBoolean(descriptor, instance, config, "disableF3",
                    "Disable F3 culling overlay", "Hide Entity Culling debug information from the F3 screen.", false);
            addBoolean(descriptor, instance, config, "skipEntityCulling",
                    "Skip entity culling", "Disable occlusion culling for entities.", false);
            addBoolean(descriptor, instance, config, "skipBlockEntityCulling",
                    "Skip block-entity culling", "Disable occlusion culling for block entities.", false);
            addBoolean(descriptor, instance, config, "forceDisplayCulling",
                    "Force display-entity culling", "Allow display entities to be culled.", false);
            addBoolean(descriptor, instance, config, "blockEntityFrustumCulling",
                    "Block-entity frustum culling", "Use the camera frustum to reject block entities outside the view.", true);
            addBoolean(descriptor, instance, config, "solidLeaves",
                    "Solid leaves", "Treat leaves as solid for occlusion culling.", false);

            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Entity Culling may not have completed initialization; retry next client tick.
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Object instance, Object config,
            String fieldName, String name, String description, boolean defaultValue)
            throws ReflectiveOperationException {
        Field field = config.getClass().getField(fieldName);
        if (field.getType() != boolean.class) return;
        descriptor.setting(SettingDefinition.bool(
                fieldName, name, description, defaultValue,
                () -> getBoolean(field, config),
                value -> {
                    try {
                        field.setBoolean(config, value);
                        Method save = instance.getClass().getMethod("writeConfig");
                        save.invoke(instance);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException("Could not save Entity Culling setting " + fieldName, e);
                    }
                }));
    }

    private static boolean getBoolean(Field field, Object target) {
        try { return field.getBoolean(target); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }
}
