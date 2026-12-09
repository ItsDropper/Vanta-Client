package name.vantaclient.client.integration;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.jar.JarFile;

/**
 * Reads the active instance's top-level Fabric JAR inventory for Vanta's mod UI.
 *
 * <p>This class deliberately does not define or invoke third-party classes.
 * Fabric Loader remains responsible for resolving and initializing ordinary
 * Fabric mods. Vanta-managed modules use the cooperative runtime API.</p>
 */
public final class FabricModInventory {
    private static final long MAX_JAR_SIZE = 128L * 1024L * 1024L;
    private static final int MAX_METADATA_BYTES = 1024 * 1024;

    private FabricModInventory() {}

    public record AvailableMod(
            String id, String name, String version, Path path, String iconPath,
            List<String> startupRequirements) {
        public AvailableMod {
            startupRequirements = List.copyOf(startupRequirements);
        }

        /** Keeps existing UI preview fixtures source-compatible. */
        public AvailableMod(String id, String name, String version, Path path, String iconPath) {
            this(id, name, version, path, iconPath,
                    List.of("Fabric Loader resolves metadata and entrypoints at startup"));
        }

        public String compatibilitySummary() {
            return String.join("; ", startupRequirements);
        }
    }

    /** Returns a deterministic snapshot of readable Fabric JARs in the active mods directory. */
    public static List<AvailableMod> getAvailableMods() {
        Path modsDirectory = FabricLoader.getInstance().getGameDir().resolve("mods");
        if (!Files.isDirectory(modsDirectory)) return List.of();

        List<AvailableMod> result = new ArrayList<>();
        try (var paths = Files.list(modsDirectory)) {
            for (Path jar : paths.filter(path -> path.getFileName().toString()
                    .toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(),
                            String.CASE_INSENSITIVE_ORDER)).toList()) {
                try {
                    if (!Files.isRegularFile(jar)) continue;
                    long size = Files.size(jar);
                    if (size <= 0 || size > MAX_JAR_SIZE) continue;

                    JsonObject metadata = readMetadata(jar);
                    if (metadata == null) continue;
                    String id = string(metadata, "id");
                    if (!id.matches("[a-z0-9][a-z0-9_.-]{0,63}")
                            || id.equals("minecraft") || id.equals("fabricloader")
                            || id.equals("dropperutils") || id.equals("fabric-api")
                            || id.startsWith("fabric-")) continue;

                    String name = string(metadata, "name");
                    String version = string(metadata, "version");
                    String icon = iconPath(metadata, id);
                    result.add(new AvailableMod(id, name.isBlank() ? id : name,
                            version, jar, icon, startupRequirements(metadata)));
                } catch (Exception | LinkageError ignored) {
                    // An unreadable or malformed optional JAR is omitted from the inventory.
                }
            }
        } catch (IOException ignored) {
            return List.of();
        }

        result.sort(Comparator.comparing(AvailableMod::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(AvailableMod::id));
        return List.copyOf(result);
    }

    private static List<String> startupRequirements(JsonObject metadata) {
        List<String> reasons = new ArrayList<>();
        reasons.add("Fabric Loader resolves metadata and entrypoints at startup");
        if (hasNonEmpty(metadata.get("mixins"))) reasons.add("declares Mixin configurations");
        if (hasNonBlankString(metadata.get("accessWidener"))) reasons.add("declares an access widener");
        if (hasNonEmpty(metadata.get("languageAdapters"))) reasons.add("declares custom language adapters");
        if (hasNonEmpty(metadata.get("jars"))) reasons.add("contains nested JAR dependencies");
        if (hasNonEmpty(metadata.get("depends")) || hasNonEmpty(metadata.get("recommends"))
                || hasNonEmpty(metadata.get("suggests")) || hasNonEmpty(metadata.get("breaks"))
                || hasNonEmpty(metadata.get("conflicts"))) {
            reasons.add("declares dependency or conflict constraints resolved by Fabric");
        }

        String environment = string(metadata, "environment");
        if (!environment.isBlank() && !environment.equals("*") && !environment.equals("client")) {
            reasons.add("environment is not client-only");
        }

        JsonElement entrypoints = metadata.get("entrypoints");
        if (entrypoints != null && entrypoints.isJsonObject()) {
            JsonObject declarations = entrypoints.getAsJsonObject();
            if (hasNonEmpty(declarations.get("main")) || hasNonEmpty(declarations.get("server"))) {
                reasons.add("declares common or server entrypoints");
            }
            JsonElement client = declarations.get("client");
            if (client != null && client.isJsonArray()) {
                for (JsonElement declaration : client.getAsJsonArray()) {
                    if (declaration.isJsonObject()) {
                        String adapter = string(declaration.getAsJsonObject(), "adapter");
                        if (!adapter.isBlank() && !adapter.equals("default")) {
                            reasons.add("uses a non-default client entrypoint adapter");
                            break;
                        }
                    }
                }
            }
        }
        return List.copyOf(reasons);
    }

    private static JsonObject readMetadata(Path jar) throws IOException {
        try (JarFile archive = new JarFile(jar.toFile())) {
            var entry = archive.getJarEntry("fabric.mod.json");
            if (entry == null) return null;
            try (InputStream input = archive.getInputStream(entry)) {
                byte[] bytes = input.readNBytes(MAX_METADATA_BYTES + 1);
                if (bytes.length > MAX_METADATA_BYTES) {
                    throw new IOException("fabric.mod.json exceeds 1 MiB");
                }
                JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
                if (!parsed.isJsonObject()) throw new IOException("fabric.mod.json is not an object");
                return parsed.getAsJsonObject();
            }
        }
    }

    private static String iconPath(JsonObject metadata, String modId) {
        JsonElement value = metadata.get("icon");
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            return value.getAsString();
        }
        if (value != null && value.isJsonObject()) {
            JsonObject icons = value.getAsJsonObject();
            if (icons.has("64")) return string(icons, "64");
            if (icons.has("32")) return string(icons, "32");
            if (icons.has("16")) return string(icons, "16");
        }
        return "assets/" + modId + "/icon.png";
    }

    private static boolean hasNonEmpty(JsonElement value) {
        if (value == null || value.isJsonNull()) return false;
        if (value.isJsonArray()) return !value.getAsJsonArray().isEmpty();
        if (value.isJsonObject()) return !value.getAsJsonObject().entrySet().isEmpty();
        return value.isJsonPrimitive() && !value.getAsString().isBlank();
    }

    private static boolean hasNonBlankString(JsonElement value) {
        return value != null && value.isJsonPrimitive()
                && value.getAsJsonPrimitive().isString() && !value.getAsString().isBlank();
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : "";
    }
}
