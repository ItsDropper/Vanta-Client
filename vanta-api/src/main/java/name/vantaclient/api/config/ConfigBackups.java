package name.vantaclient.api.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Keeps a copy of a configuration file as it was before a version migration rewrote it. */
public final class ConfigBackups {
    private ConfigBackups() {}

    /**
     * Copies {@code file} to {@code <name>.v<fromVersion>.bak} next to it. An existing backup for
     * that version is kept as is, so the earliest copy of the user's data always survives repeated
     * launches. Returns the backup path, or {@code null} when there is nothing to back up.
     */
    public static Path backupBeforeMigration(Path file, int fromVersion) throws IOException {
        if (file == null || !Files.isRegularFile(file)) return null;
        Path target = file.resolveSibling(file.getFileName() + ".v" + fromVersion + ".bak");
        if (Files.exists(target)) return target;
        Files.copy(file, target);
        return target;
    }
}
