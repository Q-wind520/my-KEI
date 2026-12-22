package top.qwind.mykei.knowledge;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileToolsTest {
    @Test
    void safeResolveRejectsTraversalAndAbsolutePaths(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("a.toml"), "a = 1");
        assertEquals(dir.resolve("a.toml").toAbsolutePath().normalize(),
                FileTools.safeResolve(dir, "a.toml").toAbsolutePath().normalize());
        assertThrows(IllegalArgumentException.class, () -> FileTools.safeResolve(dir, "../outside.txt"));
        assertThrows(IllegalArgumentException.class, () -> FileTools.safeResolve(dir, "sub/../../x"));
        assertThrows(IllegalArgumentException.class, () -> FileTools.safeResolve(dir, "/etc/passwd"));
        assertThrows(IllegalArgumentException.class, () -> FileTools.safeResolve(dir, ""));
        Files.writeString(dir.getParent().resolve("outside-test.txt"), "secret");
        try {
            Files.deleteIfExists(dir.resolve("link"));
            Files.createSymbolicLink(dir.resolve("link"), dir.getParent().resolve("outside-test.txt"));
            assertThrows(IllegalArgumentException.class, () -> FileTools.safeResolve(dir, "link"));
        } finally {
            Files.deleteIfExists(dir.getParent().resolve("outside-test.txt"));
        }
    }

    @Test
    void tailAndSearchWorkOnLines(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("latest.log");
        Files.writeString(file, "line1\nline2\nline3\nline4\nline5\n");
        assertEquals("line4\nline5", FileTools.tail(file, 2, 1000));
        String clipped = FileTools.tail(file, 10, 9);
        assertEquals(9, clipped.length());
        assertTrue(clipped.endsWith("line5"));
        Path matches = dir.resolve("matches.log");
        Files.writeString(matches, "alpha1\nbeta\nalpha2\nGamma ALPHA line4\n");
        assertEquals(List.of("alpha2", "Gamma ALPHA line4"), FileTools.search(matches, "ALPHA", 2));
        assertEquals(List.of("beta"), FileTools.search(matches, "beta", 5));
        assertTrue(FileTools.search(matches, "", 5).isEmpty());
    }

    @Test
    void redactsConfigSecrets(@TempDir Path dir) {
        String text = "apiUrl = \"https://api.deepseek.com\"\napiKey = \"sk-real-secret\"\n"
                + "otherToken = \"tok_abc\"\ntitle = \"hello sk-real-secret\"\n";
        String redacted = FileTools.redactConfigText(text, "sk-real-secret");
        assertFalse(redacted.contains("sk-real-secret"));
        assertFalse(redacted.contains("tok_abc"));
        assertTrue(redacted.contains("apiUrl = \"https://api.deepseek.com\""));
        assertTrue(redacted.contains("apiKey = \"***\""));
        assertTrue(redacted.contains("otherToken = \"***\""));
        assertTrue(FileTools.redactConfigText(null, "x").isEmpty());
    }

    @Test
    void redactsJsonAndAdditionalSecretKeyNames() {
        String json = "{\n  \"apiKey\": \"sk-json\",\n  \"authorization\": \"Bearer abc\",\n"
                + "  \"privateKey\": \"pk-1\",\n  \"accessKey\": \"ak-2\",\n  \"password\": \"pw-3\",\n"
                + "  \"passwd\": \"pw-4\",\n  \"url\": \"https://api.deepseek.com\"\n}";
        String redacted = FileTools.redactConfigText(json, "");
        for (String secret : new String[]{"sk-json", "Bearer abc", "pk-1", "ak-2", "pw-3", "pw-4"}) {
            assertFalse(redacted.contains(secret), secret);
        }
        assertTrue(redacted.contains("\"apiKey\": \"***\""));
        assertTrue(redacted.contains("\"authorization\": \"***\""));
        assertTrue(redacted.contains("\"privateKey\": \"***\""));
        assertTrue(redacted.contains("\"url\": \"https://api.deepseek.com\""));
        assertTrue(FileTools.redactConfigText("'token' = \"sk-123\"", "").contains("'token' = \"***\""));
        assertTrue(FileTools.redactConfigText("'secret': 'abc'", "").contains("'secret': '***'"));
        assertTrue(FileTools.redactConfigText("'password' = 'pw'", "").contains("'password' = '***'"));
        String bearer = FileTools.redactConfigText("Bearer abcdef123456", "");
        assertFalse(bearer.contains("abcdef123456"));
        assertTrue(bearer.contains("Bearer ***"), bearer);
    }

    @Test
    void detectsSensitiveAssignments() {
        assertFalse(FileTools.containsSensitiveData("renderDistance = 12\ntitle = \"hello\""));
        assertTrue(FileTools.containsSensitiveData("apiKey = \"sk-abc\""));
        assertTrue(FileTools.containsSensitiveData("password: hunter2"));
        assertTrue(FileTools.containsSensitiveData("{\"key\": \"value-123\"}"));
        assertTrue(FileTools.containsSensitiveData("key = \"value-123\""));
        assertTrue(FileTools.containsSensitiveData("nested.key = \"value-123\""));
        assertTrue(FileTools.containsSensitiveData("'token' = \"sk-123\""));
        assertTrue(FileTools.containsSensitiveData("'secret': 'abc'"));
        assertTrue(FileTools.containsSensitiveData("'password' = 'pw'"));
        assertTrue(FileTools.containsSensitiveData("Authorization: Bearer abcdef123456"));
        assertFalse(FileTools.containsSensitiveData("keyboard = \"qwerty\""));
        assertFalse(FileTools.containsSensitiveData("hotkey = \"K\""));
        assertFalse(FileTools.containsSensitiveData("monkey = \"x\""));
        assertFalse(FileTools.containsSensitiveData("description = \"basic configuration\""));
        assertFalse(FileTools.containsSensitiveData("note = \"bearer settings\""));
        assertTrue(FileTools.containsSensitiveData("Bearer deadbeefdeadbeef"));
        assertTrue(FileTools.redactConfigText("Bearer deadbeefdeadbeef", "").contains("Bearer ***"));
        assertEquals("basic configuration", FileTools.redactConfigText("basic configuration", ""));
        assertFalse(FileTools.containsSensitiveData(null));
        assertFalse(FileTools.containsSensitiveData(""));
    }
}
