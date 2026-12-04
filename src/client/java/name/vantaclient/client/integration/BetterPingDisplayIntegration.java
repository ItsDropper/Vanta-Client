package name.vantaclient.client.integration;

import name.vantaclient.api.ModDescriptor;
import name.vantaclient.api.setting.SettingDefinition;
import net.fabricmc.loader.api.FabricLoader;

import java.awt.Color;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Path;

/** Optional adapter for Better Ping Display's live config and native JSON writer. */
final class BetterPingDisplayIntegration {
    private BetterPingDisplayIntegration() {}

    static ModDescriptor createDescriptor() {
        if (!FabricLoader.getInstance().isModLoaded("betterpingdisplay")) return null;
        try {
            Class<?> modClass = Class.forName("com.vladmarica.betterpingdisplay.BetterPingDisplayMod");
            Object instance = modClass.getMethod("instance").invoke(null);
            if (instance == null) return null;
            Object config = modClass.getMethod("getConfig").invoke(instance);
            Path configPath = (Path) modClass.getMethod("getConfigFilePath").invoke(instance);
            if (config == null || configPath == null) return null;

            ModDescriptor.Builder descriptor = ModDescriptor.builder("betterpingdisplay", "Better Ping Display")
                    .description("Numerical player-list ping display, color and formatting settings.")
                    .version(FabricLoader.getInstance().getModContainer("betterpingdisplay")
                            .map(container -> container.getMetadata().getVersion().getFriendlyString())
                            .orElse(""));

            addBoolean(descriptor, config, "shouldAutoColorPingText", "setShouldAutoColorPingText",
                    "Automatic ping colors", "Color ping values according to latency.", true, configPath);
            addBoolean(descriptor, config, "shouldRenderPingBars", "setShouldRenderPingBars",
                    "Show vanilla ping bars", "Render the default signal bars beside numerical ping.", false, configPath);
            addString(descriptor, config, "getTextFormatString", "setTextFormatString",
                    "Ping text format", "Format string for ping values; must contain %d.", "%dms", configPath);
            addColor(descriptor, config, configPath);
            return descriptor.build();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static void addBoolean(ModDescriptor.Builder descriptor, Object config, String getter,
            String setter, String name, String description, boolean defaultValue, Path path)
            throws ReflectiveOperationException {
        Method get = config.getClass().getMethod(getter);
        Method set = config.getClass().getMethod(setter, boolean.class);
        String id = getter.equals("shouldAutoColorPingText") ? "auto_color_ping_text" : "render_ping_bars";
        descriptor.setting(SettingDefinition.bool(id, name, description, defaultValue,
                () -> invokeBoolean(get, config),
                value -> {
                    invokeUnchecked(set, config, value);
                    persist(config, path);
                }));
    }

    private static void addString(ModDescriptor.Builder descriptor, Object config, String getter,
            String setter, String name, String description, String defaultValue, Path path)
            throws ReflectiveOperationException {
        Method get = config.getClass().getMethod(getter);
        Method set = config.getClass().getMethod(setter, String.class);
        descriptor.setting(SettingDefinition.string("ping_text_format", name, description,
                defaultValue, 64,
                () -> (String) invokeUnchecked(get, config),
                value -> {
                    if (!value.contains("%d"))
                        throw new IllegalArgumentException("Ping format must contain %d");
                    invokeUnchecked(set, config, value);
                    persist(config, path);
                }));
    }

    private static void addColor(ModDescriptor.Builder descriptor, Object config, Path path)
            throws ReflectiveOperationException {
        Method get = config.getClass().getMethod("getTextColor");
        Method set = config.getClass().getMethod("setTextColor", Color.class);
        descriptor.setting(SettingDefinition.string("ping_text_color", "Ping text color",
                "Custom ping text color in #RRGGBB format; used when automatic colors are disabled.",
                colorHex((Color) get.invoke(config)), 7,
                () -> colorHex((Color) invokeUnchecked(get, config)),
                value -> {
                    if (!value.matches("#[0-9a-fA-F]{6}"))
                        throw new IllegalArgumentException("Color must use #RRGGBB format");
                    invokeUnchecked(set, config, new Color(Integer.parseInt(value.substring(1), 16)));
                    persist(config, path);
                }));
    }

    private static boolean invokeBoolean(Method method, Object target) {
        return (Boolean) invokeUnchecked(method, target);
    }

    private static Object invokeUnchecked(Method method, Object target, Object... args) {
        try { return invoke(method, target, args); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static Object invoke(Method method, Object target, Object... args)
            throws ReflectiveOperationException {
        return method.invoke(target, args);
    }

    private static void persist(Object config, Path path) {
        try {
            config.getClass().getMethod("writeToFile", File.class).invoke(config, path.toFile());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not save Better Ping Display configuration", e);
        }
    }

    private static String colorHex(Color color) {
        return "#%02X%02X%02X".formatted(color.getRed(), color.getGreen(), color.getBlue());
    }
}
