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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.ActionGate;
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

    private static KeiTool policyTool(String name, PermissionLevel permission, boolean confirm, boolean alwaysConfirm,
                                      String preview, java.util.function.Function<JsonObject, ToolResult> fn) {
        return new KeiTool() {
            @Override public String name() { return name; }
            @Override public String description() { return "desc " + name; }
            @Override public JsonObject inputSchema() { JsonObject o = new JsonObject(); o.addProperty("type", "object"); return o; }
            @Override public PermissionLevel permission() { return permission; }
            @Override public boolean requiresConfirmation() { return confirm; }
            @Override public boolean alwaysConfirm() { return alwaysConfirm; }
            @Override public String preview(JsonObject args) { return preview == null ? KeiTool.super.preview(args) : preview; }
            @Override public ToolResult execute(JsonObject args) { return fn.apply(args); }
        };
    }

    @Test
    void operatorToolsAlwaysConfirmAndIgnoreSessionAndConfirmWrites(@TempDir Path dir) {
        AtomicInteger confirmations = new AtomicInteger();
        AtomicInteger executes = new AtomicInteger();
        AtomicBoolean confirmWrites = new AtomicBoolean(false);
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            confirmations.incrementAndGet();
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_SESSION);
        }, 8000, confirmWrites::get);
        registry.register(policyTool("op.tool", PermissionLevel.OPERATOR, true, false, null,
                args -> { executes.incrementAndGet(); return ToolResult.ok(new JsonPrimitive("ok")); }));
        assertTrue(registry.execute("op.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertTrue(registry.execute("op.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertEquals(2, confirmations.get());
        assertEquals(2, executes.get());
    }

    @Test
    void webSearchStyleAlwaysConfirmSurvivesConfirmWritesFalse(@TempDir Path dir) {
        AtomicInteger confirmations = new AtomicInteger();
        AtomicBoolean confirmWrites = new AtomicBoolean(false);
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            confirmations.incrementAndGet();
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_SESSION);
        }, 8000, confirmWrites::get);
        registry.register(policyTool("web.search", PermissionLevel.OBSERVE, true, true, null,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        assertTrue(registry.execute("web.search", new JsonObject(), PermissionLevel.OBSERVE).ok());
        assertTrue(registry.execute("web.search", new JsonObject(), PermissionLevel.OBSERVE).ok());
        assertEquals(1, confirmations.get());
    }

    @Test
    void playMutatingSkippedWhenConfirmWritesFalse(@TempDir Path dir) {
        AtomicInteger confirmations = new AtomicInteger();
        AtomicBoolean confirmWrites = new AtomicBoolean(false);
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            confirmations.incrementAndGet();
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE);
        }, 8000, confirmWrites::get);
        registry.register(policyTool("play.tool", PermissionLevel.PLAY, true, false, null,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        assertTrue(registry.execute("play.tool", new JsonObject(), PermissionLevel.PLAY).ok());
        assertEquals(0, confirmations.get());
    }

    @Test
    void playMutatingAllowsSessionApproval(@TempDir Path dir) {
        AtomicInteger confirmations = new AtomicInteger();
        AtomicBoolean confirmWrites = new AtomicBoolean(true);
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            confirmations.incrementAndGet();
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_SESSION);
        }, 8000, confirmWrites::get);
        registry.register(policyTool("play.tool", PermissionLevel.PLAY, true, false, null,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        assertTrue(registry.execute("play.tool", new JsonObject(), PermissionLevel.PLAY).ok());
        assertTrue(registry.execute("play.tool", new JsonObject(), PermissionLevel.PLAY).ok());
        assertEquals(1, confirmations.get());
        registry.clearSessionApprovals();
        assertTrue(registry.execute("play.tool", new JsonObject(), PermissionLevel.PLAY).ok());
        assertEquals(2, confirmations.get());
    }

    @Test
    void previewRedactsSecretsInSummaryAndAudit(@TempDir Path dir) throws Exception {
        AtomicReference<String> summaryRef = new AtomicReference<>();
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            summaryRef.set(s);
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE);
        }, 8000, () -> true, "sk-live-123");
        registry.register(policyTool("secret.tool", PermissionLevel.OPERATOR, true, false,
                "run /give secret sk-live-123", args -> ToolResult.ok(new JsonPrimitive("ok"))));
        assertTrue(registry.execute("secret.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertNotNull(summaryRef.get());
        assertTrue(summaryRef.get().contains("run /give"));
        assertFalse(summaryRef.get().contains("sk-live-123"));
        assertTrue(summaryRef.get().contains("***"));
        JsonObject audit = JsonParser.parseString(lastAuditLine(dir)).getAsJsonObject();
        assertTrue(audit.has("preview"));
        assertTrue(audit.get("preview").getAsString().contains("run /give"));
        assertFalse(audit.get("preview").getAsString().contains("sk-live-123"));
        assertTrue(audit.get("preview").getAsString().contains("***"));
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

    private static final class TestGate implements ActionGate {
        final ActionController controller = new ActionController();
        final boolean visible;

        TestGate(boolean visible) {
            this.visible = visible;
        }

        @Override public boolean ensureWritableVisible() { return visible; }
        @Override public ActionController controller() { return controller; }
    }

    private static KeiTool contextTool(String name, PermissionLevel permission, boolean confirm,
                                       java.util.function.Function<ToolContext, ToolResult> fn) {
        return new KeiTool() {
            @Override public String name() { return name; }
            @Override public String description() { return "desc " + name; }
            @Override public JsonObject inputSchema() { return new JsonObject(); }
            @Override public PermissionLevel permission() { return permission; }
            @Override public boolean requiresConfirmation() { return confirm; }
            @Override public ToolResult execute(JsonObject args) { return ToolResult.error("should use ctx"); }
            @Override public ToolResult execute(JsonObject args, ToolContext ctx) { return fn.apply(ctx); }
        };
    }

    @Test
    void mutatingToolBlockedWhenVisibilityGateReturnsFalse(@TempDir Path dir) {
        TestGate gate = new TestGate(false);
        AtomicBoolean executed = new AtomicBoolean();
        ToolRegistry registry = new ToolRegistry(dir,
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        registry.setActionGate(gate);
        registry.register(policyTool("play.tool", PermissionLevel.PLAY, true, false, null, args -> {
            executed.set(true);
            return ToolResult.ok(new JsonPrimitive("ok"));
        }));
        ToolResult result = registry.execute("play.tool", new JsonObject(), PermissionLevel.PLAY);
        assertFalse(result.ok());
        assertTrue(result.error().toLowerCase().contains("visible"));
        assertFalse(executed.get());
        assertFalse(gate.controller.isActive());
    }

    @Test
    void mutatingToolRunsInsideActionAndUsesCombinedCancel(@TempDir Path dir) throws Exception {
        TestGate gate = new TestGate(true);
        ToolRegistry registry = new ToolRegistry(dir,
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        registry.setActionGate(gate);
        AtomicReference<ToolContext> captured = new AtomicReference<>();
        registry.register(contextTool("play.tool", PermissionLevel.PLAY, true, ctx -> {
            captured.set(ctx);
            assertSame(gate.controller, ctx.actions());
            assertFalse(ctx.cancelled());
            return ToolResult.ok(new JsonPrimitive("ok"));
        }));
        ToolResult result = registry.execute("play.tool", new JsonObject(), PermissionLevel.PLAY);
        assertTrue(result.ok());
        assertNotNull(captured.get());
        assertFalse(gate.controller.isActive());

        registry.register(contextTool("slow.tool", PermissionLevel.PLAY, true, ctx -> {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (!ctx.cancelled() && System.nanoTime() < deadline) {
                try {
                    Thread.sleep(5);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            return ctx.cancelled() ? ToolResult.error("Cancelled") : ToolResult.ok(new JsonPrimitive("late"));
        }));
        ExecutorService exec = Executors.newSingleThreadExecutor();
        try {
            Future<ToolResult> future = exec.submit(() -> registry.execute("slow.tool", new JsonObject(), PermissionLevel.PLAY));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (!gate.controller.isActive() && System.nanoTime() < deadline) {
                Thread.sleep(5);
            }
            assertTrue(gate.controller.isActive());
            gate.controller.cancel();
            ToolResult slowResult = future.get(2, TimeUnit.SECONDS);
            assertFalse(slowResult.ok());
            assertTrue(slowResult.error().toLowerCase().contains("cancel"));
            assertFalse(gate.controller.isActive());
        } finally {
            exec.shutdownNow();
        }
    }

    @Test
    void visibilityGateIsCheckedBeforeAskingConfirmation(@TempDir Path dir) {
        TestGate gate = new TestGate(false);
        AtomicInteger confirmations = new AtomicInteger();
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            confirmations.incrementAndGet();
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE);
        }, 8000);
        registry.setActionGate(gate);
        registry.register(policyTool("play.tool", PermissionLevel.PLAY, true, false, null,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        ToolResult result = registry.execute("play.tool", new JsonObject(), PermissionLevel.PLAY);
        assertFalse(result.ok());
        assertEquals(0, confirmations.get(), "confirmation must not be requested when the write is not allowed");
    }

    @Test
    void playToolUnderOperatorPermissionStillAllowsSessionApproval(@TempDir Path dir) {
        AtomicInteger confirmations = new AtomicInteger();
        AtomicInteger executes = new AtomicInteger();
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            confirmations.incrementAndGet();
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_SESSION);
        }, 8000);
        registry.register(new KeiTool() {
            @Override public String name() { return "play.tool"; }
            @Override public String description() { return "desc"; }
            @Override public JsonObject inputSchema() { return new JsonObject(); }
            @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
            @Override public boolean requiresConfirmation() { return true; }
            @Override public ToolResult execute(JsonObject args) {
                executes.incrementAndGet();
                return ToolResult.ok(new JsonPrimitive("ok"));
            }
        });
        // ConfirmationHandler does not receive allowSession in newer overload, but
        // session approval behavior under operator permission must still work.
        assertTrue(registry.execute("play.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertTrue(registry.execute("play.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertEquals(1, confirmations.get());
        assertEquals(2, executes.get());
    }

    @Test
    void operatorToolStillPerCallEvenUnderOperatorPermissionAndHidesSession(@TempDir Path dir) {
        AtomicInteger confirmations = new AtomicInteger();
        AtomicBoolean allowSessionSeen = new AtomicBoolean(true);
        ToolRegistry registry = new ToolRegistry(dir, new ConfirmationHandler() {
            @Override
            public CompletableFuture<ConfirmationResult> confirm(String toolName, JsonObject args, String summary) {
                return confirm(toolName, args, summary, true);
            }
            @Override
            public CompletableFuture<ConfirmationResult> confirm(String toolName, JsonObject args, String summary,
                                                                 boolean allowSession) {
                confirmations.incrementAndGet();
                allowSessionSeen.set(allowSession);
                return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_SESSION);
            }
        }, 8000);
        registry.register(policyTool("op.tool", PermissionLevel.OPERATOR, true, false, null,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        assertTrue(registry.execute("op.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertTrue(registry.execute("op.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertEquals(2, confirmations.get());
        assertFalse(allowSessionSeen.get());
    }

    @Test
    void allowAllSkipsAllFutureConfirmationsUntilSessionCleared(@TempDir Path dir) throws Exception {
        AtomicInteger confirmations = new AtomicInteger();
        ToolRegistry registry = new ToolRegistry(dir, (n, a, s) -> {
            confirmations.incrementAndGet();
            return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ALL);
        }, 8000);
        registry.register(tool("op.tool", PermissionLevel.OPERATOR, true,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        registry.register(tool("play.tool", PermissionLevel.PLAY, true,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        registry.register(new KeiTool() {
            @Override public String name() { return "always.tool"; }
            @Override public String description() { return "always"; }
            @Override public JsonObject inputSchema() { return new JsonObject(); }
            @Override public PermissionLevel permission() { return PermissionLevel.OBSERVE; }
            @Override public boolean alwaysConfirm() { return true; }
            @Override public ToolResult execute(JsonObject args) { return ToolResult.ok(new JsonPrimitive("ok")); }
        });

        assertTrue(registry.execute("op.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertEquals("prompted", JsonParser.parseString(lastAuditLine(dir)).getAsJsonObject()
                .get("approval").getAsString());
        assertTrue(registry.isSessionAllowAll());
        assertTrue(registry.execute("op.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertEquals("allow_all", JsonParser.parseString(lastAuditLine(dir)).getAsJsonObject()
                .get("approval").getAsString());
        assertTrue(registry.execute("play.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertEquals("allow_all", JsonParser.parseString(lastAuditLine(dir)).getAsJsonObject()
                .get("approval").getAsString());
        assertTrue(registry.execute("always.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertEquals(1, confirmations.get());

        registry.clearSessionApprovals();
        assertFalse(registry.isSessionAllowAll());
        assertTrue(registry.execute("op.tool", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertEquals(2, confirmations.get());
    }

    @Test
    void operatorAlwaysConfirmToolStillHidesSessionApproval(@TempDir Path dir) {
        AtomicBoolean allowSessionSeen = new AtomicBoolean(true);
        ToolRegistry registry = new ToolRegistry(dir, new ConfirmationHandler() {
            @Override
            public CompletableFuture<ConfirmationResult> confirm(String toolName, JsonObject args, String summary) {
                return confirm(toolName, args, summary, true);
            }
            @Override
            public CompletableFuture<ConfirmationResult> confirm(String toolName, JsonObject args, String summary,
                                                                 boolean allowSession) {
                allowSessionSeen.set(allowSession);
                return CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE);
            }
        }, 8000);
        registry.register(policyTool("op.always", PermissionLevel.OPERATOR, false, true, null,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        assertTrue(registry.execute("op.always", new JsonObject(), PermissionLevel.OPERATOR).ok());
        assertFalse(allowSessionSeen.get());
    }
}
