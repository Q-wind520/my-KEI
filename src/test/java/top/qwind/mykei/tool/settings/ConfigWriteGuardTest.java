package top.qwind.mykei.tool.settings;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigWriteGuardTest {
    @Test
    void validatesAllowedRawTargets(@TempDir Path dir) throws Exception {
        Path base = dir.toAbsolutePath().normalize();
        assertEquals(base.resolve("some.toml"), ConfigWriteGuard.validateRawTarget(base, "some.toml"));
        assertEquals(base.resolve("sub").resolve("a.json"), ConfigWriteGuard.validateRawTarget(base, "sub/a.json"));
        Files.createDirectories(base.resolve("sub"));
        Files.writeString(base.resolve("sub/a.json"), "{}");
        assertEquals(base.resolve("sub").resolve("a.json"), ConfigWriteGuard.validateRawTarget(base, "sub/a.json"));
    }

    @Test
    void rejectsTraversalProtectedNamesTmpAndSymlinkEscapes(@TempDir Path dir) throws Exception {
        Path configDir = Files.createDirectories(dir.resolve("config"));
        Path outside = Files.writeString(dir.resolve("outside.toml"), "secret = 1");
        Files.createSymbolicLink(configDir.resolve("escape.toml"), outside);
        Files.createSymbolicLink(configDir.resolve("linkdir"), dir);
        assertThrows(IllegalArgumentException.class, () -> ConfigWriteGuard.validateRawTarget(configDir, "../x"));
        assertThrows(IllegalArgumentException.class, () -> ConfigWriteGuard.validateRawTarget(configDir, "/etc/passwd"));
        assertThrows(IllegalArgumentException.class, () -> ConfigWriteGuard.validateRawTarget(configDir, "mykei-client.toml"));
        assertThrows(IllegalArgumentException.class, () -> ConfigWriteGuard.validateRawTarget(configDir, "MYKEI-CLIENT.TOML"));
        assertThrows(IllegalArgumentException.class, () -> ConfigWriteGuard.validateRawTarget(configDir, "a.tmp"));
        assertThrows(IllegalArgumentException.class, () -> ConfigWriteGuard.validateRawTarget(configDir, "escape.toml"));
        assertThrows(IllegalArgumentException.class, () -> ConfigWriteGuard.validateRawTarget(configDir, "linkdir/outside.toml"));
        assertThrows(IllegalArgumentException.class, () -> ConfigWriteGuard.validateRawTarget(configDir, ""));
        assertThrows(IllegalArgumentException.class, () -> ConfigWriteGuard.validateRawTarget(configDir, null));
    }

    @Test
    void detectsSensitiveKeyNamesWithoutFlaggingKeyboard() {
        assertTrue(ConfigWriteGuard.isSensitiveKey("apiKey"));
        assertTrue(ConfigWriteGuard.isSensitiveKey("mod.password"));
        assertTrue(ConfigWriteGuard.isSensitiveKey("token"));
        assertTrue(ConfigWriteGuard.isSensitiveKey("key"));
        assertTrue(ConfigWriteGuard.isSensitiveKey("nested.key"));
        assertTrue(ConfigWriteGuard.isSensitiveKey("privateKey"));
        assertFalse(ConfigWriteGuard.isSensitiveKey("keyboard"));
        assertFalse(ConfigWriteGuard.isSensitiveKey("renderDistance"));
        assertFalse(ConfigWriteGuard.isSensitiveKey("keybinds"));
    }
}
