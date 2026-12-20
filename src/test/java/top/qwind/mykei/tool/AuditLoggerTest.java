package top.qwind.mykei.tool;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AuditLoggerTest {
    @Test
    void appendsJsonLinesAndRedactsSecrets(@TempDir Path dir) throws Exception {
        Path auditDir = dir.resolve("nested/audit");
        AuditLogger logger = new AuditLogger(auditDir, "sk-secret-123");
        JsonObject first = new JsonObject();
        first.addProperty("tool", "test.echo");
        first.addProperty("error", "failed with sk-secret-123");
        logger.log(first);
        JsonObject second = new JsonObject();
        second.addProperty("tool", "test.other");
        second.addProperty("ok", true);
        logger.log(second);

        try (var files = Files.list(auditDir)) {
            List<Path> list = files.toList();
            assertEquals(1, list.size());
            Path file = list.get(0);
            assertTrue(file.getFileName().toString().matches("\\d{4}-\\d{2}-\\d{2}\\.jsonl"));
            List<String> lines = Files.readAllLines(file);
            assertEquals(2, lines.size());
            JsonObject line1 = JsonParser.parseString(lines.get(0)).getAsJsonObject();
            assertEquals("test.echo", line1.get("tool").getAsString());
            assertFalse(line1.get("error").getAsString().contains("sk-secret-123"));
            assertTrue(line1.get("error").getAsString().contains("***"));
            assertTrue(line1.has("time"));
            JsonObject line2 = JsonParser.parseString(lines.get(1)).getAsJsonObject();
            assertEquals("test.other", line2.get("tool").getAsString());
        }
    }
}
