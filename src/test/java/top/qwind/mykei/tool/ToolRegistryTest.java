package top.qwind.mykei.tool;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ToolRegistryTest {
    private static KeiTool tool(String name, PermissionLevel permission, boolean confirm,
                                java.util.function.Function<JsonObject, ToolResult> fn) {
        return new KeiTool() {
            @Override public String name() { return name; }
            @Override public String description() { return "desc " + name; }
            @Override public JsonObject inputSchema() { JsonObject o = new JsonObject(); o.addProperty("type", "object"); return o; }
            @Override public PermissionLevel permission() { return permission; }
            @Override public boolean requiresConfirmation() { return confirm; }
            @Override public ToolResult execute(JsonObject args) { return fn.apply(args); }
        };
    }

    private static String lastAuditLine(Path dir) throws Exception {
        try (var files = Files.list(dir)) {
            Path file = files.filter(p -> p.getFileName().toString().endsWith(".jsonl")).findFirst().orElseThrow();
            List<String> lines = Files.readAllLines(file);
            return lines.get(lines.size() - 1);
        }
    }

    @Test
    void executesRegisteredToolAndAudits(@TempDir Path dir) throws Exception {
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        registry.register(tool("test.echo", PermissionLevel.OBSERVE, false,
                args -> ToolResult.ok(new JsonPrimitive(args.get("text").getAsString()))));
        JsonObject args = new JsonObject();
        args.addProperty("text", "hi");
        ToolResult result = registry.execute("test.echo", args, PermissionLevel.OBSERVE);
        assertTrue(result.ok());
        assertTrue(result.toJson().contains("\"hi\""));
        String title = registry.schemas().get(0).name();
        assertEquals("test.echo", title);
        JsonObject audit = JsonParser.parseString(lastAuditLine(dir)).getAsJsonObject();
        assertEquals("test.echo", audit.get("tool").getAsString());
        assertEquals("observe", audit.get("permission").getAsString());
        assertTrue(audit.get("ok").getAsBoolean());
        assertTrue(audit.has("time"));
    }

    @Test
    void rejectsUnknownTool(@TempDir Path dir) throws Exception {
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.DENY), 8000);
        ToolResult result = registry.execute("nope", new JsonObject(), PermissionLevel.OBSERVE);
        assertFalse(result.ok());
        assertTrue(result.error().toLowerCase().contains("unknown") || result.error().contains("未知"));
        assertFalse(lastAuditLine(dir).isEmpty());
    }

    @Test
    void rejectsInsufficientPermission(@TempDir Path dir) {
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        AtomicBoolean executed = new AtomicBoolean();
        registry.register(tool("play.tool", PermissionLevel.PLAY, false, args -> {
            executed.set(true);
            return ToolResult.ok(new JsonPrimitive("x"));
        }));
        ToolResult result = registry.execute("play.tool", new JsonObject(), PermissionLevel.OBSERVE);
        assertFalse(result.ok());
        assertTrue(result.error().toLowerCase().contains("permission") || result.error().contains("权限"));
        assertFalse(executed.get());
    }

    @Test
    void deniesWhenConfirmationDenied(@TempDir Path dir) {
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.DENY), 8000);
        AtomicBoolean executed = new AtomicBoolean();
        registry.register(tool("confirm.tool", PermissionLevel.OBSERVE, true, args -> {
            executed.set(true);
            return ToolResult.ok(new JsonPrimitive("x"));
        }));
        ToolResult result = registry.execute("confirm.tool", new JsonObject(), PermissionLevel.OBSERVE);
        assertFalse(result.ok());
        assertFalse(executed.get());
    }

    @Test
    void allowsSessionConfirmationReuse(@TempDir Path dir) {
        AtomicInteger confirmations = new AtomicInteger();
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            confirmations.incrementAndGet();
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_SESSION);
        }, 8000);
        registry.register(tool("confirm.tool", PermissionLevel.OBSERVE, true, args -> ToolResult.ok(new JsonPrimitive("ok"))));
        assertTrue(registry.execute("confirm.tool", new JsonObject(), PermissionLevel.OBSERVE).ok());
        assertTrue(registry.execute("confirm.tool", new JsonObject(), PermissionLevel.OBSERVE).ok());
        assertEquals(1, confirmations.get());
        registry.clearSessionApprovals();
        assertTrue(registry.execute("confirm.tool", new JsonObject(), PermissionLevel.OBSERVE).ok());
        assertEquals(2, confirmations.get());
    }

    @Test
    void wrapsToolExceptionAsErrorAndAudits(@TempDir Path dir) throws Exception {
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        registry.register(tool("fail", PermissionLevel.OBSERVE, false, args -> {
            throw new IllegalStateException("kaboom");
        }));
        ToolResult result = registry.execute("fail", new JsonObject(), PermissionLevel.OBSERVE);
        assertFalse(result.ok());
        assertTrue(result.error().contains("kaboom"));
        assertFalse(JsonParser.parseString(lastAuditLine(dir)).getAsJsonObject().get("ok").getAsBoolean());
    }

    @Test
    void truncatesOversizedResult(@TempDir Path dir) {
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 50);
        String big = "a".repeat(500);
        registry.register(tool("big", PermissionLevel.OBSERVE, false, args -> ToolResult.ok(new JsonPrimitive(big))));
        ToolResult result = registry.execute("big", new JsonObject(), PermissionLevel.OBSERVE);
        assertTrue(result.ok());
        assertTrue(result.truncated());
        assertTrue(result.toJson().length() < 300);
        assertFalse(result.toJson().contains(big));
    }

    @Test
    void confirmationSummaryIncludesArgumentsAndCancelAfterAllowSkipsExecution(@TempDir Path dir) {
        AtomicReference<String> summaryRef = new AtomicReference<>();
        AtomicBoolean cancelled = new AtomicBoolean(false);
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            summaryRef.set(s);
            cancelled.set(true);
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE);
        }, 8000);
        AtomicBoolean executed = new AtomicBoolean(false);
        registry.register(tool("confirm.tool", PermissionLevel.OBSERVE, true, args -> {
            executed.set(true);
            return ToolResult.ok(new JsonPrimitive("x"));
        }));
        JsonObject args = new JsonObject();
        args.addProperty("query", "iron ingot");
        ToolResult result = registry.execute("confirm.tool", args, PermissionLevel.OBSERVE, cancelled::get);
        assertNotNull(summaryRef.get());
        assertTrue(summaryRef.get().contains("query"));
        assertTrue(summaryRef.get().contains("iron ingot"));
        assertFalse(result.ok());
        assertFalse(executed.get());
    }

    @Test
    void oversizedErrorIsTruncatedWithoutDuplication(@TempDir Path dir) {
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 50);
        registry.register(tool("fail", PermissionLevel.OBSERVE, false, args -> {
            throw new IllegalStateException("e".repeat(500));
        }));
        ToolResult result = registry.execute("fail", new JsonObject(), PermissionLevel.OBSERVE);
        assertFalse(result.ok());
        assertTrue(result.truncated());
        assertTrue(result.toJson().length() < 250);
    }

    @Test
    void confirmationExceptionFailsClosed(@TempDir Path dir) {
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            throw new IllegalStateException("handler crashed");
        }, 8000);
        AtomicBoolean executed = new AtomicBoolean();
        registry.register(tool("confirm.tool", PermissionLevel.OBSERVE, true, args -> {
            executed.set(true);
            return ToolResult.ok(new JsonPrimitive("x"));
        }));
        ToolResult result = registry.execute("confirm.tool", new JsonObject(), PermissionLevel.OBSERVE);
        assertFalse(result.ok());
        assertFalse(executed.get());
    }
}
