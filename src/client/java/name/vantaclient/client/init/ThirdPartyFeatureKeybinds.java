package name.vantaclient.client.init;

import com.mojang.blaze3d.platform.InputConstants;
import name.vantaclient.api.VantaClientApi;
import name.vantaclient.api.feature.FeatureDescriptor;
import name.vantaclient.client.integration.BuiltInFeatures;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Toggle shortcuts for features registered through the API. Integrations are discovered after
 * Minecraft has loaded its options, so each mapping is added to the options array at runtime and
 * its saved key is read back from {@code options.txt} here. Features without a toggle get no key.
 */
public final class ThirdPartyFeatureKeybinds {
    private record Bound(FeatureDescriptor feature, KeyMapping mapping) {}

    private static final Map<String, Bound> BOUND = new LinkedHashMap<>();
    private static final Map<String, String> DISPLAY = new LinkedHashMap<>();
    private static boolean installed;

    private ThirdPartyFeatureKeybinds() {}

    /** Starts listening for registry changes and binds features that are already registered. */
    public static void install() {
        if (installed) return;
        installed = true;
        VantaClientApi.features().addListener(registry ->
                Minecraft.getInstance().execute(ThirdPartyFeatureKeybinds::sync));
        Minecraft.getInstance().execute(ThirdPartyFeatureKeybinds::sync);
    }

    static void sync() {
        for (FeatureDescriptor feature : VantaClientApi.features().snapshot()) {
            if (feature.ownerModId().equals(BuiltInFeatures.OWNER) || !feature.hasToggle()
                    || BOUND.containsKey(feature.key())) continue;
            try {
                bind(feature);
            } catch (RuntimeException failure) {
                System.err.println("[Vanta Client] Could not bind a key for " + feature.key() + ": "
                        + failure.getMessage());
            }
        }
    }

    private static void bind(FeatureDescriptor feature) {
        String name = "key." + feature.ownerModId() + ".feature." + feature.id();
        InputConstants.Key key = resolveKey(name, feature.defaultKeybind());
        KeyMapping mapping = Keybinds.nativeRegister(
                new KeyMapping(name, key.getType(), key.getValue(), Keybinds.CATEGORY));
        BOUND.put(feature.key(), new Bound(feature, mapping));
        DISPLAY.put(name, feature.name());
    }

    private static InputConstants.Key resolveKey(String mappingName, String defaultKey) {
        String saved = savedKeyName(mappingName);
        for (String candidate : new String[] {saved, defaultKey}) {
            if (candidate == null || candidate.isBlank()) continue;
            try {
                return InputConstants.getKey(candidate);
            } catch (RuntimeException ignored) {
                // Unknown key name: fall through to the next candidate.
            }
        }
        return InputConstants.UNKNOWN;
    }

    /** Reads {@code key_<mapping>:<key>} from the game's options file, if present. */
    private static String savedKeyName(String mappingName) {
        try {
            Path options = Minecraft.getInstance().gameDirectory.toPath().resolve("options.txt");
            if (!Files.isRegularFile(options)) return null;
            String prefix = "key_" + mappingName + ":";
            for (String line : Files.readAllLines(options)) {
                if (!line.startsWith(prefix)) continue;
                String value = line.substring(prefix.length());
                int modifier = value.indexOf(':');
                return modifier >= 0 ? value.substring(0, modifier) : value;
            }
        } catch (java.io.IOException | RuntimeException ignored) {
            // A missing or unreadable options file just means the default key is used.
        }
        return null;
    }

    /** Consumes queued presses; toggles only when gameplay input is allowed. */
    public static void tick(boolean gameplayInputAllowed) {
        for (Bound bound : BOUND.values()) {
            while (bound.mapping().consumeClick()) {
                if (!gameplayInputAllowed) continue;
                FeatureDescriptor feature = VantaClientApi.features()
                        .find(bound.feature().ownerModId(), bound.feature().id());
                if (feature == null || !feature.isAvailable()) continue;
                try {
                    feature.setEnabled(!feature.isEnabled());
                } catch (RuntimeException failure) {
                    System.err.println("[Vanta Client] Toggle failed for " + feature.key() + ": "
                            + failure.getMessage());
                }
            }
        }
    }

    public static List<KeyMapping> mappings() {
        List<KeyMapping> result = new ArrayList<>();
        for (Bound bound : BOUND.values()) result.add(bound.mapping());
        return result;
    }

    /** Human-readable action name for one of these mappings, or {@code null} for other mappings. */
    public static String displayName(KeyMapping mapping) {
        return mapping == null ? null : DISPLAY.get(mapping.getName());
    }
}
