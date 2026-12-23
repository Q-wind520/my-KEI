package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import top.qwind.mykei.agent.AgentException;
import top.qwind.mykei.agent.AgentMessage;
import top.qwind.mykei.agent.ChatModel;
import top.qwind.mykei.agent.ModelResponse;
import top.qwind.mykei.agent.ToolCall;
import top.qwind.mykei.agent.ToolSchema;
import top.qwind.mykei.session.ChatSession;
import top.qwind.mykei.session.SessionMessage;
import top.qwind.mykei.session.SessionStore;
import top.qwind.mykei.tool.ConfirmationHandler;
import top.qwind.mykei.tool.ConfirmationResult;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolRegistry;
import top.qwind.mykei.tool.ToolResult;

class KeiChatControllerTest {
    private ExecutorService executor;

    @AfterEach
    void tearDown() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    static final class FakeModel implements ChatModel {
        final Deque<Object> responses = new ArrayDeque<>();
        final List<List<AgentMessage>> requests = new ArrayList<>();
        CountDownLatch blockLatch;

        FakeModel then(ModelResponse response) {
            responses.add(response);
            return this;
        }

        @Override
        public ModelResponse complete(List<AgentMessage> messages, List<ToolSchema> tools, AtomicBoolean cancelled)
                throws AgentException {
            requests.add(List.copyOf(messages));
            if (blockLatch != null) {
                try {
                    blockLatch.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            Object next = responses.poll();
            if (next instanceof AgentException ex) {
                throw ex;
            }
            if (next == null) {
                return new ModelResponse("default reply", List.of());
            }
            return (ModelResponse) next;
        }
    }

    private static KeiTool tool(String name, boolean confirm, java.util.function.Function<JsonObject, ToolResult> fn) {
        return new KeiTool() {
            @Override public String name() { return name; }
            @Override public String description() { return "test " + name; }
            @Override public JsonObject inputSchema() { return new JsonObject(); }
            @Override public PermissionLevel permission() { return PermissionLevel.OBSERVE; }
            @Override public boolean requiresConfirmation() { return confirm; }
            @Override public ToolResult execute(JsonObject args) { return fn.apply(args); }
        };
    }

    private static ExecutorService preparedExecutor() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "mykei-test-agent");
            thread.setDaemon(true);
            return thread;
        });
    }

    private static void awaitIdle(KeiChatController controller, ExecutorService exec) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (controller.isRunning() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertFalse(controller.isRunning(), "controller still running");
        exec.shutdown();
        exec.awaitTermination(2, TimeUnit.SECONDS);
    }

    @Test
    void sendPersistsUserToolAndAssistantMessages(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "echo", "{\"text\":\"hi\"}"))))
                .then(new ModelResponse("Answer from tool", List.of()));
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        registry.register(tool("echo", false, args -> ToolResult.ok(new JsonPrimitive("echo:hi"))));
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats")), registry, exec,
                3, "sk-test");
        registry.setConfirmationHandler(controller);

        assertNotNull(controller.currentSession());
        controller.send("hello");
        awaitIdle(controller, exec);

        assertEquals(2, model.requests.size());
        assertEquals(List.of("call:echo", "result:echo:ok"), controller.toolEvents());
        List<SessionMessage> messages = controller.messages();
        assertEquals(3, messages.size());
        assertEquals("user", messages.get(0).role());
        assertEquals("hello", messages.get(0).content());
        assertEquals("tool", messages.get(1).role());
        assertEquals("echo: ok", messages.get(1).content());
        assertEquals("assistant", messages.get(2).role());
        assertEquals("Answer from tool", messages.get(2).content());
        assertEquals("hello", controller.currentSession().title());
        String sessionId = controller.currentSession().id();
        ChatSession reloaded = new SessionStore(dir.resolve("chats")).load(sessionId).orElseThrow();
        assertEquals(3, reloaded.messages().size());
        KeiMetricsTracker.TurnStats stats = controller.metrics();
        assertEquals(2, stats.historyMessages());
        assertEquals(1, stats.userMessages());
        assertEquals(1, stats.assistantMessages());
        assertEquals(1, stats.toolMessages());
        assertTrue(stats.estimatedContextTokens() > 0);
        assertEquals(1, stats.measuredTurns());
        assertTrue(stats.completionTokens() > 0);
    }

    @Test
    void rejectsSecondSendWhileRunningAndStopCancels(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel().then(new ModelResponse("late", List.of()));
        model.blockLatch = new CountDownLatch(1);
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit2"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats2")), registry, exec, 3, "sk-test");
        registry.setConfirmationHandler(controller);

        controller.send("first");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (model.requests.isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertTrue(controller.isRunning());
        controller.send("second");
        assertEquals(1, controller.messages().stream().filter(m -> "user".equals(m.role())).count());
        controller.stop();
        model.blockLatch.countDown();
        awaitIdle(controller, exec);

        assertEquals(1, model.requests.size());
        List<SessionMessage> messages = controller.messages();
        assertEquals(2, messages.size());
        assertEquals("first", messages.get(0).content());
        assertEquals("（已停止）", messages.get(1).content());
    }

    @Test
    void blankApiKeyShowsHintWithoutCallingModelAndEmptyInputIgnored(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel().then(new ModelResponse("never", List.of()));
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats")), registry, exec,
                3, "");
        registry.setConfirmationHandler(controller);
        controller.send("   ");
        assertTrue(controller.messages().isEmpty());
        controller.send("hi");
        assertEquals(0, model.requests.size());
        assertFalse(controller.isRunning());
        List<SessionMessage> messages = controller.messages();
        assertEquals(2, messages.size());
        assertTrue(messages.get(1).content().contains("API Key"));
        exec.shutdown();
        assertTrue(exec.awaitTermination(2, TimeUnit.SECONDS));
    }

    @Test
    void apiKeySupplierIsCheckedAtSendTime(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel().then(new ModelResponse("ok", List.of()));
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        AtomicReference<String> key = new AtomicReference<>("");
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats")),
                registry, exec, 3, key::get);
        registry.setConfirmationHandler(controller);

        controller.send("before key");
        assertEquals(0, model.requests.size());
        assertFalse(controller.isRunning());
        assertTrue(controller.messages().get(1).content().contains("API Key"));

        key.set("sk-test");
        controller.send("after key");
        awaitIdle(controller, exec);
        assertEquals(1, model.requests.size());
        assertTrue(controller.messages().stream().anyMatch(m -> "ok".equals(m.content())));
    }

    @Test
    void confirmationDenyAndAllowSessionFlow(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "confirm.tool", "{}"))))
                .then(new ModelResponse("denied reply", List.of()))
                .then(new ModelResponse(null, List.of(
                        new ToolCall("c2", "confirm.tool", "{}"),
                        new ToolCall("c3", "confirm.tool", "{}"))))
                .then(new ModelResponse("allowed reply", List.of()));
        AtomicInteger executions = new AtomicInteger();
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.DENY), 8000);
        registry.register(tool("confirm.tool", true, args -> {
            executions.incrementAndGet();
            return ToolResult.ok(new JsonPrimitive("ok"));
        }));
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats")), registry, exec,
                3, "sk-test");
        registry.setConfirmationHandler(controller);

        controller.send("first");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (controller.pendingConfirmation() == null && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertNotNull(controller.pendingConfirmation());
        assertEquals("confirm.tool", controller.pendingConfirmation().toolName());
        assertTrue(controller.pendingConfirmation().allowSession());
        controller.resolveConfirmation(ConfirmationResult.DENY);
        while (controller.isRunning() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertFalse(controller.isRunning());
        assertEquals(0, executions.get());
        assertTrue(controller.currentSession().messages().stream().anyMatch(m -> "tool".equals(m.role()) && m.content().contains("error")));

        controller.send("second");
        long deadline2 = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (controller.pendingConfirmation() == null && System.nanoTime() < deadline2) {
            Thread.sleep(10);
        }
        controller.resolveConfirmation(ConfirmationResult.ALLOW_SESSION);
        while (controller.isRunning() && System.nanoTime() < deadline2) {
            Thread.sleep(10);
        }
        assertFalse(controller.isRunning());
        assertEquals(2, executions.get());
        assertEquals(4, model.requests.size());
        assertFalse(model.requests.get(0).stream().anyMatch(m -> "second".equals(m.content())));
        assertTrue(controller.messages().stream().anyMatch(m -> "allowed reply".equals(m.content())));
        exec.shutdown();
        assertTrue(exec.awaitTermination(2, TimeUnit.SECONDS));
    }

    @Test
    void stopBeforeConfirmDeniesAndStalePendingIsCleared(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel().then(new ModelResponse("late", List.of()));
        model.blockLatch = new CountDownLatch(1);
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.DENY), 8000);
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats")), registry, exec,
                3, "sk-test");
        registry.setConfirmationHandler(controller);
        controller.send("first");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (model.requests.isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        controller.stop();
        CompletableFuture<ConfirmationResult> denied = controller.confirm("web.search", new JsonObject(), "summary");
        assertEquals(ConfirmationResult.DENY, denied.get(1, TimeUnit.SECONDS));
        assertNull(controller.pendingConfirmation());
        model.blockLatch.countDown();
        awaitIdle(controller, exec);

        FakeModel model2 = new FakeModel().then(new ModelResponse("ok", List.of()));
        model2.blockLatch = new CountDownLatch(1);
        ExecutorService exec2 = preparedExecutor();
        ToolRegistry registry2 = new ToolRegistry(dir.resolve("audit2"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.DENY), 8000);
        KeiChatController controller2 = new KeiChatController(model2, new SessionStore(dir.resolve("chats2")), registry2,
                exec2, 3, "sk-test");
        registry2.setConfirmationHandler(controller2);
        controller2.send("go");
        while (model2.requests.isEmpty()) {
            Thread.sleep(10);
        }
        CompletableFuture<ConfirmationResult> pendingFuture = controller2.confirm("web.search", new JsonObject(), "summary");
        assertNotNull(controller2.pendingConfirmation());
        pendingFuture.cancel(true);
        assertNull(controller2.pendingConfirmation());
        controller2.stop();
        model2.blockLatch.countDown();
        awaitIdle(controller2, exec2);
    }

    @Test
    void sessionManagementAndAppendOnlyFullContext(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel()
                .then(new ModelResponse("a1", List.of()))
                .then(new ModelResponse("a2", List.of()));
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats")), registry, exec,
                3, "sk-test");
        registry.setConfirmationHandler(controller);

        String firstId = controller.currentSession().id();
        controller.send("one");
        awaitIdle(controller, exec);
        // Executor already shut down; send once more through a fresh controller with maxHistoryMessages=2 to test trimming.
        ChatSession second = controller.newSession();
        assertNotNull(second);
        assertNotEquals(firstId, second.id());
        assertTrue(controller.sessions().size() >= 2);
        assertTrue(controller.selectSession(firstId));
        assertEquals(firstId, controller.currentSession().id());
        assertFalse(controller.selectSession("missing-id"));
        int beforeDelete = controller.sessions().size();
        assertTrue(controller.deleteCurrentSession());
        assertEquals(beforeDelete - 1, controller.sessions().size());
        assertNotEquals(firstId, controller.currentSession().id());

        FakeModel trimModel = new FakeModel()
                .then(new ModelResponse("r1", List.of()))
                .then(new ModelResponse("r2", List.of()))
                .then(new ModelResponse("r3", List.of()));
        ExecutorService exec2 = preparedExecutor();
        KeiChatController trimmed = new KeiChatController(trimModel, new SessionStore(dir.resolve("chats3")),
                new ToolRegistry(dir.resolve("audit3"), (n, a, s) ->
                        CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000),
                exec2, 3, "sk-test");
        trimmed.send("m1");
        while (trimmed.isRunning()) Thread.sleep(10);
        trimmed.send("m2");
        while (trimmed.isRunning()) Thread.sleep(10);
        trimmed.send("m3");
        while (trimmed.isRunning()) Thread.sleep(10);
        List<AgentMessage> thirdRequest = trimModel.requests.get(2);
        // append-only full context: all previous user/assistant turns plus the new user message
        assertEquals(6, thirdRequest.size());
        assertEquals("system", thirdRequest.get(0).role().wireName());
        assertEquals("user", thirdRequest.get(1).role().wireName());
        assertEquals("m1", thirdRequest.get(1).content());
        assertEquals("assistant", thirdRequest.get(2).role().wireName());
        assertEquals("r1", thirdRequest.get(2).content());
        assertEquals("user", thirdRequest.get(3).role().wireName());
        assertEquals("m2", thirdRequest.get(3).content());
        assertEquals("assistant", thirdRequest.get(4).role().wireName());
        assertEquals("r2", thirdRequest.get(4).content());
        assertEquals("user", thirdRequest.get(5).role().wireName());
        assertEquals("m3", thirdRequest.get(5).content());
        exec2.shutdown();
        assertTrue(exec2.awaitTermination(2, TimeUnit.SECONDS));
    }

    @Test
    void operatorAllowAllSkipsFollowingConfirmationsInSession(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "op.tool", "{}"))))
                .then(new ModelResponse(null, List.of(new ToolCall("c2", "op.tool", "{}"))))
                .then(new ModelResponse("done", List.of()));
        AtomicInteger executions = new AtomicInteger();
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.DENY), 8000);
        registry.register(playTool("op.tool", PermissionLevel.OPERATOR, true, args -> {
            executions.incrementAndGet();
            return ToolResult.ok(new JsonPrimitive("ok"));
        }));
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats")),
                registry, exec, 3, () -> "sk-test", () -> PermissionLevel.OPERATOR);
        registry.setConfirmationHandler(controller);

        controller.send("do it");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (controller.pendingConfirmation() == null && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertNotNull(controller.pendingConfirmation());
        assertFalse(controller.pendingConfirmation().allowSession());
        controller.resolveConfirmation(ConfirmationResult.ALLOW_ALL);
        awaitIdle(controller, exec);

        assertEquals(2, executions.get());
        assertEquals(3, model.requests.size());
        assertFalse(controller.isRunning());
    }

    private static KeiTool playTool(String name, PermissionLevel permission, boolean confirm,
                                    java.util.function.Function<JsonObject, ToolResult> fn) {
        return new KeiTool() {
            @Override public String name() { return name; }
            @Override public String description() { return "test " + name; }
            @Override public JsonObject inputSchema() { return new JsonObject(); }
            @Override public PermissionLevel permission() { return permission; }
            @Override public boolean requiresConfirmation() { return confirm; }
            @Override public ToolResult execute(JsonObject args) { return fn.apply(args); }
        };
    }

    @Test
    void operatorConfirmationDoesNotAllowSession(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "op.tool", "{}"))))
                .then(new ModelResponse(null, List.of(new ToolCall("c2", "op.tool", "{}"))))
                .then(new ModelResponse("done", List.of()));
        AtomicInteger executions = new AtomicInteger();
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.DENY), 8000);
        registry.register(playTool("op.tool", PermissionLevel.OPERATOR, true, args -> {
            executions.incrementAndGet();
            return ToolResult.ok(new JsonPrimitive("ok"));
        }));
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats")), registry, exec,
                3, () -> "sk-test", () -> PermissionLevel.OPERATOR);
        registry.setConfirmationHandler(controller);

        controller.send("first");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (controller.pendingConfirmation() == null && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertNotNull(controller.pendingConfirmation());
        assertFalse(controller.pendingConfirmation().allowSession());
        controller.resolveConfirmation(ConfirmationResult.ALLOW_SESSION);
        while (controller.isRunning() && executions.get() < 1 && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        while (controller.isRunning() && controller.pendingConfirmation() == null && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertNotNull(controller.pendingConfirmation());
        assertFalse(controller.pendingConfirmation().allowSession());
        controller.resolveConfirmation(ConfirmationResult.ALLOW_ONCE);
        awaitIdle(controller, exec);
        assertEquals(2, executions.get());
        assertEquals(3, model.requests.size());
    }

    @Test
    void permissionSupplierIsReadAtToolTime(@TempDir Path dir) throws Exception {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "play.tool", "{}"))))
                .then(new ModelResponse("first done", List.of()))
                .then(new ModelResponse(null, List.of(new ToolCall("c2", "play.tool", "{}"))))
                .then(new ModelResponse("second done", List.of()));
        AtomicInteger executions = new AtomicInteger();
        ExecutorService exec = preparedExecutor();
        ToolRegistry registry = new ToolRegistry(dir.resolve("audit"),
                (n, a, s) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 8000);
        registry.register(playTool("play.tool", PermissionLevel.PLAY, false, args -> {
            executions.incrementAndGet();
            return ToolResult.ok(new JsonPrimitive("ok"));
        }));
        AtomicReference<PermissionLevel> permission = new AtomicReference<>(PermissionLevel.PLAY);
        KeiChatController controller = new KeiChatController(model, new SessionStore(dir.resolve("chats")), registry, exec,
                3, () -> "sk-test", permission::get);
        registry.setConfirmationHandler(controller);

        controller.send("first");
        awaitIdle(controller, exec);
        assertEquals(1, executions.get());
        assertTrue(controller.messages().stream().anyMatch(m -> "first done".equals(m.content())));

        permission.set(PermissionLevel.OBSERVE);
        // Prepared executor is shut down after awaitIdle, so use a fresh controller for the second turn.
        ExecutorService exec2 = preparedExecutor();
        KeiChatController controller2 = new KeiChatController(model, new SessionStore(dir.resolve("chats")), registry, exec2,
                3, () -> "sk-test", permission::get);
        registry.setConfirmationHandler(controller2);
        controller2.send("second");
        awaitIdle(controller2, exec2);
        assertEquals(1, executions.get());
        assertTrue(controller2.messages().stream().anyMatch(m -> "tool".equals(m.role()) && m.content().contains("error")));
        assertTrue(controller2.messages().stream().anyMatch(m -> "second done".equals(m.content())));
    }
}
