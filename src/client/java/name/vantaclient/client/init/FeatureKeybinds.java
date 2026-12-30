package name.vantaclient.client.init;

import name.vantaclient.client.feature.Feature;
import name.vantaclient.client.feature.FeatureRegistry;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.client.platform.ClientPlatform;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Optional per-feature toggle shortcuts.
 *
 * Bindings are registered with Fabric so Minecraft persists them in its normal
 * options key-mapping store and exposes them in the Controls screen.
 */
public final class FeatureKeybinds {
    public record Binding(Feature feature, KeyMapping mapping) {}

    private static final List<Binding> BINDINGS = new ArrayList<>();
    private static boolean registered;

    private FeatureKeybinds() {}

    public static void register() {
        if (registered) return;
        registered = true;

        for (Feature feature : FeatureRegistry.FEATURES) {
            String id = feature.getClass().getSimpleName()
                    .replaceFirst("Feature$", "")
                    .toLowerCase(Locale.ROOT);
            String translationKey = "key.dropperutils.feature." + id;
            KeyMapping mapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                    translationKey,
                    InputConstants.Type.KEYBOARD,
                    InputConstants.UNKNOWN.getValue(),
                    Keybinds.CATEGORY));
            BINDINGS.add(new Binding(feature, mapping));
        }

        KeyMapping.resetMapping();
    }

    public static List<Binding> bindings() {
        return List.copyOf(BINDINGS);
    }

    public static KeyMapping mappingFor(Feature feature) {
        if (feature == null) return null;
        for (Binding binding : BINDINGS) {
            if (binding.feature() == feature) return binding.mapping();
        }
        return null;
    }

    /**
     * Consume every queued press even while a screen is open so opening and
     * closing a menu cannot replay a shortcut after returning to gameplay.
     */
    public static void tick(boolean gameplayInputAllowed) {
        for (Binding binding : BINDINGS) {
            while (binding.mapping().consumeClick()) {
                if (!gameplayInputAllowed) continue;
                binding.feature().toggle();
                // Without this a shortcut toggle was forgotten on restart.
                binding.feature().saveConfig();
                name.vantaclient.client.config.DropperUtilsConfig.save();
            }
        }
    }

    /** Native registration path used when Fabric's KeyMappingHelper is unavailable. */
    public static void registerNative() {
        if (registered) return;
        registered = true;
        for (Feature feature : FeatureRegistry.FEATURES) {
            String id = feature.getClass().getSimpleName()
                    .replaceFirst("Feature$", "")
                    .toLowerCase(Locale.ROOT);
            String translationKey = "key.dropperutils.feature." + id;
            KeyMapping mapping = Keybinds.nativeRegister(new KeyMapping(
                    translationKey, InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(),
                    Keybinds.CATEGORY));
            BINDINGS.add(new Binding(feature, mapping));
        }
        KeyMapping.resetMapping();
    }
}
