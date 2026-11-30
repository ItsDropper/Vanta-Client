package name.vantaclient.api.config;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigBackupsTest {
    @Test
    void copiesTheOriginalOnce(@TempDir Path dir) throws Exception {
        Path config = dir.resolve("config.json");
        Files.writeString(config, "{\"configVersion\":3}");
        Path backup = ConfigBackups.backupBeforeMigration(config, 3);
        assertEquals("config.json.v3.bak", backup.getFileName().toString());
        assertEquals("{\"configVersion\":3}", Files.readString(backup));

        Files.writeString(config, "{\"configVersion\":24}");
        assertEquals(backup, ConfigBackups.backupBeforeMigration(config, 3));
        assertEquals("{\"configVersion\":3}", Files.readString(backup), "earliest copy is kept");
    }

    @Test
    void differentVersionsGetDifferentBackups(@TempDir Path dir) throws Exception {
        Path config = dir.resolve("config.json");
        Files.writeString(config, "a");
        Path first = ConfigBackups.backupBeforeMigration(config, 1);
        Path second = ConfigBackups.backupBeforeMigration(config, 2);
        assertNotEquals(first, second);
    }

    @Test
    void missingFileIsNotAnError(@TempDir Path dir) throws Exception {
        assertNull(ConfigBackups.backupBeforeMigration(dir.resolve("nope.json"), 1));
        assertNull(ConfigBackups.backupBeforeMigration(null, 1));
    }
}
