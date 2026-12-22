package top.qwind.mykei.tool.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupStoreTest {
    @Test
    void createsBackupsWithManifestCopyChangesAndPrunesToFifty(@TempDir Path dir) throws Exception {
        BackupStore store = new BackupStore(dir.resolve("backups"));
        Path source = dir.resolve("options.txt");
        Files.writeString(source, "renderDistance:12\n语言:中文\n");
        BackupStore.BackupRef latest = null;
        for (int i = 0; i < 51; i++) {
            List<SettingChange> changes = List.of(
                    new SettingChange("option", "renderDistance", new JsonPrimitive(i), new JsonPrimitive(i + 1), "live"),
                    new SettingChange("option", "fov", new JsonPrimitive(70), new JsonPrimitive(71), "live"));
            Map<String, String> metadata = Map.of("file", "options.txt", "index", String.valueOf(i));
            latest = store.create("options", metadata, changes, source, "options.txt");
            if (i == 0) {
                Thread.sleep(2);
            }
        }
        List<BackupStore.BackupRef> backups = store.list();
        assertEquals(50, backups.size());
        assertEquals(latest.id(), backups.get(0).id());
        assertEquals("50", backups.get(0).manifest().getAsJsonObject("metadata").get("index").getAsString());
        assertEquals("options", backups.get(0).manifest().get("kind").getAsString());
        assertEquals("options.txt", backups.get(0).manifest().get("file").getAsString());
        JsonElement changes = backups.get(0).manifest().get("changes");
        assertEquals(2, changes.getAsJsonArray().size());
        assertEquals("renderDistance", changes.getAsJsonArray().get(0).getAsJsonObject().get("key").getAsString());
        assertEquals(51, changes.getAsJsonArray().get(0).getAsJsonObject().get("newValue").getAsInt());
        assertTrue(store.latest("options").isPresent());
        assertTrue(store.latest("raw").isEmpty());
        assertEquals(backups.get(0).id(), store.latest(null).orElseThrow().id());
        assertEquals(backups.get(1).id(), store.find(backups.get(1).id()).orElseThrow().id());
        assertTrue(store.find("missing").isEmpty());

        Path target = dir.resolve("restored-options.txt");
        store.restoreCopy(backups.get(0), target);
        assertEquals("renderDistance:12\n语言:中文\n", Files.readString(target));
    }

    @Test
    void restoreCopyFailsWhenBackupHasNoCopy(@TempDir Path dir) throws Exception {
        BackupStore store = new BackupStore(dir.resolve("backups"));
        BackupStore.BackupRef ref = store.create("raw", Map.of("file", "x.json"), List.of(
                new SettingChange("raw", "x.json", new JsonPrimitive(""), new JsonPrimitive("{}"), "restart")),
                null, "missing");
        assertThrows(Exception.class, () -> store.restoreCopy(ref, dir.resolve("target.json")));
    }
}
