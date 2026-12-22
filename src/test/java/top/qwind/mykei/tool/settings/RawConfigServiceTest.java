package top.qwind.mykei.tool.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RawConfigServiceTest {
    private static RawConfigService service(Path root, BackupStore backups) throws Exception {
        return new RawConfigService(Files.createDirectories(root.resolve("config")), backups, 2000);
    }

    @Test
    void previewDoesNotWriteAndShowsDiff(@TempDir Path dir) throws Exception {
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        RawConfigService service = service(dir, backups);
        Path configDir = dir.resolve("config");
        Files.writeString(configDir.resolve("a.json"), "{\n  \"a\": 1\n}\n");
        String preview = service.previewWrite("a.json", "{\n  \"a\": 2\n}\n");
        assertTrue(preview.contains("- "), preview);
        assertTrue(preview.contains("+ "), preview);
        assertTrue(preview.contains("2"));
        assertTrue(Files.readString(configDir.resolve("a.json")).contains("\"a\": 1"));
    }

    @Test
    void writesBacksUpAndRestoresExistingFile(@TempDir Path dir) throws Exception {
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        RawConfigService service = service(dir, backups);
        Path configDir = dir.resolve("config");
        Path target = configDir.resolve("a.json");
        Files.writeString(target, "{\n  \"old\": true\n}\n");
        JsonObject result = service.write("a.json", "{\n  \"new\": true\n}\n");
        String backupId = result.get("backupId").getAsString();
        assertTrue(result.get("restartHint").getAsBoolean());
        assertTrue(result.get("diff").getAsString().contains("old"));
        assertTrue(Files.readString(target).contains("\"new\""));
        BackupStore.BackupRef ref = backups.find(backupId).orElseThrow();
        assertEquals("raw", ref.manifest().get("kind").getAsString());
        assertTrue(ref.manifest().has("file"));
        assertEquals("{\n  \"old\": true\n}\n", Files.readString(ref.directory().resolve("file")));
        JsonObject restored = service.restore(ref);
        assertEquals("a.json", restored.get("file").getAsString());
        assertEquals("{\n  \"old\": true\n}\n", Files.readString(target));
    }

    @Test
    void writesNewFileAndRestoreDeletesIt(@TempDir Path dir) throws Exception {
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        RawConfigService service = service(dir, backups);
        Path target = dir.resolve("config").resolve("sub/new.toml");
        JsonObject result = service.write("sub/new.toml", "enabled = true\n");
        assertTrue(Files.exists(target));
        BackupStore.BackupRef ref = backups.find(result.get("backupId").getAsString()).orElseThrow();
        assertFalse(ref.manifest().has("file"));
        service.restore(ref);
        assertFalse(Files.exists(target));
    }

    @Test
    void rejectsInvalidFormatsProtectedPathsSensitiveDataAndOversize(@TempDir Path dir) throws Exception {
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        RawConfigService service = service(dir, backups);
        Path configDir = dir.resolve("config");
        Files.writeString(configDir.resolve("bad.toml"), "a = 1\n");
        assertThrows(Exception.class, () -> service.write("bad.toml", "a = [\n"));
        assertEquals("a = 1\n", Files.readString(configDir.resolve("bad.toml")));
        Files.writeString(configDir.resolve("bad.json"), "{\"a\":1}");
        assertThrows(Exception.class, () -> service.write("bad.json", "{"));
        assertEquals("{\"a\":1}", Files.readString(configDir.resolve("bad.json")));
        assertThrows(IllegalArgumentException.class, () -> service.write("mykei-client.toml", "x = 1"));
        assertThrows(IllegalArgumentException.class, () -> service.write("../x.json", "{}"));
        assertThrows(IllegalArgumentException.class, () -> service.write("../x.json", "{}"));
        assertThrows(Exception.class, () -> service.write("big.json", "{\"a\":\"" + "x".repeat(130 * 1024) + "\"}"));
        Files.writeString(configDir.resolve("secret.toml"), "apiKey = \"sk-old\"\n");
        Exception oldSecret = assertThrows(Exception.class,
                () -> service.write("secret.toml", "other = 1\n"));
        assertTrue(oldSecret.getMessage().contains("sensitive"));
        assertThrows(Exception.class, () -> service.write("new.toml", "password: hunter2\n"));
        String preview = service.previewWrite("bad.json", "{");
        assertTrue(preview.startsWith("Invalid config write:"), preview);
    }
}
