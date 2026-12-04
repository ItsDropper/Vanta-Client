package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Optional adapter for Better Block Entities' native storage and runtime cache. */
final class BetterBlockEntitiesIntegration {
    private static final String GLOBAL_SCOPE = "betterblockentities.client.BBE$GlobalScope";
    private static final List<String> BOOLEAN_SETTINGS = List.of(
            "optimize.master", "optimize.chest", "optimize.shulker", "optimize.sign",
            "optimize.decoratedpot", "optimize.banner", "optimize.bell", "optimize.bed",
            "optimize.copper_golem_statue", "optimize.shelf", "optimize.campfire",
            "animation.chest", "animation.shulker", "animation.bell", "animation.decoratedpot",
            "misc.christmas_chest", "misc.sign_text", "misc.sign_text_culling"
    );

    private BetterBlockEntitiesIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("betterblockentities")) return null;
        try {
            Class<?> scope = Class.forName(GLOBAL_SCOPE);
            Object config = scope.getField("CONFIG").get(null);
            Object main = config.getClass().getField("MAIN").get(config);
            if (main == null) return null;

            ModDescriptor.Builder descriptor = ModDescriptor.builder("betterblockentities", "Better Block Entities")
                    .description("Block-entity rendering optimizations, animations and visual settings.")
                    .version(FabricLoader.getInstance().getModContainer("betterblockentities")
                            .map(container -> container.getMetadata().getVersion().getFriendlyString())
                            .orElse(""));

            for (String key : BOOLEAN_SETTINGS) addBoolean(descriptor, main, key);
            addInteger(descriptor, main, "misc.sign_text_distance", "Sign text render distance",
                    "Maximum distance for rendering sign text.", 1, 64, 16);
            addEnumChoice(descriptor, main, "misc.banner_graphics", "Banner graphics",
                    "Select the banner rendering quality.", "betterblockentities.client.gui.option.EnumTypes$BannerGraphicsType",
                    List.of("FAST", "FANCY"), 1);
            addEnumChoice(descriptor, main, "misc.update_scheduler", "Update scheduler",
                    "Select the block-entity update scheduling strategy.", "betterblockentities.client.gui.option.EnumTypes$UpdateSchedulerType",
                    List.of("FAST", "SMART"), 1);
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // BBE initializes its storage during its client entrypoint; retry discovery later.
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Object storage, String key)
            throws ReflectiveOperationException {
        Object option = getOption(storage, key);
        Object current = option.getClass().getMethod("getValue").invoke(option);
        if (!(current instanceof Boolean value)) return;
        boolean defaultValue = !key.equals("misc.christmas_chest");
        descriptor.setting(SettingDefinition.bool(key.replace('.', '_'), humanize(key),
                "Better Block Entities setting: " + humanize(key) + ".", defaultValue,
                () -> (Boolean) getValueUnchecked(storage, key),
                selected -> update(storage, key, selected)));
    }

    private static void addInteger(ModDescriptor.Builder descriptor, Object storage, String key,
            String name, String description, int minimum, int maximum, int defaultValue)
            throws ReflectiveOperationException {
        Object current = getOption(storage, key).getClass().getMethod("getValue").invoke(getOption(storage, key));
        if (!(current instanceof Integer value) || value < minimum || value > maximum
                || defaultValue < minimum || defaultValue > maximum) return;
        descriptor.setting(SettingDefinition.integer(key.replace('.', '_'), name, description,
                defaultValue, minimum, maximum,
                () -> ((Number) getValueUnchecked(storage, key)).intValue(),
                selected -> update(storage, key, selected)));
    }

    private static void addEnumChoice(ModDescriptor.Builder descriptor, Object storage, String key,
            String name, String description, String enumClassName, List<String> choices, int defaultValue)
            throws ReflectiveOperationException {
        Object current = getOption(storage, key).getClass().getMethod("getValue").invoke(getOption(storage, key));
        if (!(current instanceof Integer value) || value < 0 || value >= choices.size()) return;
        if (defaultValue < 0 || defaultValue >= choices.size()) return;
        descriptor.setting(SettingDefinition.choice(key.replace('.', '_'), name, description,
                choices, choices.get(defaultValue),
                () -> {
                    int selected = ((Number) getValueUnchecked(storage, key)).intValue();
                    return selected >= 0 && selected < choices.size() ? choices.get(selected) : choices.get(defaultValue);
                },
                selected -> {
                    int index = choices.indexOf(selected);
                    if (index < 0) throw new IllegalArgumentException("Unknown BBE option: " + selected);
                    update(storage, key, index);
                }));
    }

    private static Object getOption(Object storage, String key) throws ReflectiveOperationException {
        return storage.getClass().getMethod("getOption", String.class).invoke(storage, key);
    }

    private static Object getValueUnchecked(Object storage, String key) {
        try { return getOption(storage, key).getClass().getMethod("getValue").invoke(getOption(storage, key)); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static void update(Object storage, String key, Object value) {
        try {
            storage.getClass().getMethod("setOption", String.class, Object.class).invoke(storage, key, value);
            Class<?> configClass = Class.forName("betterblockentities.client.gui.config.BBEConfig");
            configClass.getMethod("save", storage.getClass()).invoke(null, storage);
            configClass.getMethod("updateConfigCache").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not save Better Block Entities setting " + key, e);
        }
    }

    private static String humanize(String key) {
        return key.replace('.', ' ').replace('_', ' ');
    }
}
