package top.qwind.mykei.agent;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import top.qwind.mykei.tool.AuditLogger;
import top.qwind.mykei.tool.ConfirmationHandler;
import top.qwind.mykei.tool.ConfirmationResult;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolRegistry;
import top.qwind.mykei.tool.ToolResult;

class AgentRuntimeTest {
    private static final ConfirmationHandler ALLOW = (name, args, summary) ->
            CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE);

    private static KeiTool tool(String name, PermissionLevel permission, java.util.function.Function<JsonObject, ToolResult> fn) {
        return new KeiTool() {
            @Override public String name() { return name; }
            @Override public String description() { return "test " + name; }
            @Override public JsonObject inputSchema() { return new JsonObject(); }
            @Override public PermissionLevel permission() { return permission; }
            @Override public ToolResult execute(JsonObject args) { return fn.apply(args); }
        };
    }

    private static ToolRegistry registry(Path dir, KeiTool... tools) {
        ToolRegistry registry = new ToolRegistry(dir, ALLOW, 8000);
        for (KeiTool tool : tools) {
            registry.register(tool);
        }
        return registry;
    }

    static final class FakeModel implements ChatModel {
        final Deque<Object> responses = new ArrayDeque<>();
        final List<List<AgentMessage>> requests = new ArrayList<>();
        final List<List<ToolSchema>> toolRequests = new ArrayList<>();
        Runnable afterFirst = null;

        FakeModel then(ModelResponse response) {
            responses.add(response);
            return this;
        }

        FakeModel thenThrow(AgentException ex) {
            responses.add(ex);
            return this;
        }

        @Override
        public ModelResponse complete(List<AgentMessage> messages, List<ToolSchema> tools, AtomicBoolean cancelled) throws AgentException {
            requests.add(List.copyOf(messages));
            toolRequests.add(List.copyOf(tools));
            if (requests.size() == 1 && afterFirst != null) {
                afterFirst.run();
            }
            Object next = responses.poll();
            if (next instanceof AgentException ex) {
                throw ex;
            }
            if (next == null) {
                throw new AgentException("no more fake responses");
            }
            return (ModelResponse) next;
        }
    }

    @Test
    void executesToolCallAndFeedsResultBack(@TempDir Path dir) {
        List<String> events = new ArrayList<>();
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("call_1", "echo", "{\"text\":\"hi\"}"))))
                .then(new ModelResponse("final answer", List.of()));
        ToolRegistry registry = registry(dir, tool("echo", PermissionLevel.OBSERVE,
                args -> ToolResult.ok(new JsonPrimitive("echo:" + args.get("text").getAsString()))));
        AgentRuntime runtime = new AgentRuntime(model, registry, 3, "system prompt");
        AgentListener listener = new AgentListener() {
            @Override public void onToolCall(ToolCall call) { events.add("call:" + call.name()); }
            @Override public void onToolResult(String toolName, ToolResult result) { events.add("result:" + toolName + ":" + result.ok()); }
            @Override public void onAssistantMessage(String content) { events.add("assistant:" + content); }
        };

        List<AgentMessage> history = List.of(AgentMessage.user("previous"), AgentMessage.assistant("previous answer"));
        AgentTurnResult result = runtime.run(history, "now", PermissionLevel.OBSERVE, new AtomicBoolean(false), listener);

        assertNull(result.error());
        assertFalse(result.cancelled());
        assertEquals("final answer", result.content());
        assertEquals(List.of("echo"), result.toolCalls());
        assertEquals(List.of("call:echo", "result:echo:true", "assistant:final answer"), events);
        assertEquals(2, model.requests.size());
        List<AgentMessage> second = model.requests.get(1);
        assertEquals(List.of("system", "user", "assistant", "user", "assistant", "tool"), second.stream().map(m -> m.role().wireName()).toList());
        AgentMessage toolMessage = second.get(second.size() - 1);
        assertEquals("call_1", toolMessage.toolCallId());
        assertTrue(toolMessage.content().contains("echo:hi"));
        assertEquals("system prompt", second.get(0).content());
        assertEquals("previous", second.get(1).content());
        assertEquals("previous answer", second.get(2).content());
        assertEquals("now", second.get(3).content());
        assertEquals(AgentMessage.Role.ASSISTANT, second.get(4).role());
        assertEquals("call_1", second.get(4).toolCalls().get(0).id());
    }

    @Test
    void attachesToolImagesAsFollowUpUserMessage(@TempDir Path dir) throws Exception {
        Path image = dir.resolve("screen.png");
        Files.write(image, new byte[]{1, 2, 3});
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("call_shot", "screen.screenshot", "{}"))))
                .then(new ModelResponse("I see grass.", List.of()));
        ToolRegistry registry = registry(dir, tool("screen.screenshot", PermissionLevel.OBSERVE,
                args -> ToolResult.ok(new JsonPrimitive("shot"), List.of(image))));
        AgentRuntime runtime = new AgentRuntime(model, registry, 3, "system prompt");
        AgentTurnResult result = runtime.run(List.of(), "what do you see?", PermissionLevel.OBSERVE,
                new AtomicBoolean(false), null);
        assertNull(result.error());
        assertEquals("I see grass.", result.content());
        List<AgentMessage> second = model.requests.get(1);
        assertEquals(List.of("system", "user", "assistant", "tool", "user"),
                second.stream().map(m -> m.role().wireName()).toList());
        AgentMessage imageMessage = second.get(second.size() - 1);
        assertTrue(imageMessage.content().contains("screen.screenshot"));
        assertEquals(List.of(image), imageMessage.imagePaths());
    }

    @Test
    void aggregatesUsageTimingAndFirstResponseMetrics(@TempDir Path dir) {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "echo", "{}")), new TokenUsage(100, 15, 70, 30)))
                .then(new ModelResponse("final", List.of(), new TokenUsage(150, 25, 100, 50)));
        ToolRegistry registry = registry(dir, tool("echo", PermissionLevel.OBSERVE,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        AgentRuntime runtime = new AgentRuntime(model, registry, 3, "sys");
        AgentTurnResult result = runtime.run(List.of(), "question", PermissionLevel.OBSERVE, new AtomicBoolean(false), null);
        assertNull(result.error());
        assertEquals(2, result.modelCalls());
        assertEquals(250, result.usage().promptTokens());
        assertEquals(40, result.usage().completionTokens());
        assertEquals(170, result.usage().cacheHitTokens());
        assertEquals(80, result.usage().cacheMissTokens());
        assertTrue(result.durationMs() >= 0);
        assertTrue(result.firstResponseMs() >= 0);
        assertTrue(result.modelDurationMs() >= 0);
    }

    @Test
    void handlesMultipleToolCallsInOneResponse(@TempDir Path dir) {
        FakeModel model = new FakeModel()
                .then(new ModelResponse("thinking", List.of(
                        new ToolCall("c1", "a", "{}"),
                        new ToolCall("c2", "b", "{}"))))
                .then(new ModelResponse("done", List.of()));
        ToolRegistry registry = registry(dir,
                tool("a", PermissionLevel.OBSERVE, args -> ToolResult.ok(new JsonPrimitive("A"))),
                tool("b", PermissionLevel.OBSERVE, args -> ToolResult.ok(new JsonPrimitive("B"))));
        AgentRuntime runtime = new AgentRuntime(model, registry, 3, "sys");
        AgentTurnResult result = runtime.run(List.of(), "question", PermissionLevel.OBSERVE, new AtomicBoolean(false), null);
        assertNull(result.error());
        assertEquals("done", result.content());
        assertEquals(List.of("a", "b"), result.toolCalls());
        List<AgentMessage> second = model.requests.get(1);
        assertEquals(2, second.stream().filter(m -> m.role() == AgentMessage.Role.TOOL).count());
    }

    @Test
    void toolExceptionBecomesErrorResultWithoutCrashing(@TempDir Path dir) {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "boom", "{}"))))
                .then(new ModelResponse("recovered", List.of()));
        ToolRegistry registry = registry(dir, tool("boom", PermissionLevel.OBSERVE, args -> {
            throw new IllegalStateException("kaboom");
        }));
        AgentRuntime runtime = new AgentRuntime(model, registry, 3, "sys");
        AgentTurnResult result = runtime.run(List.of(), "question", PermissionLevel.OBSERVE, new AtomicBoolean(false), null);
        assertNull(result.error());
        assertEquals("recovered", result.content());
        AgentMessage toolMessage = model.requests.get(1).get(model.requests.get(1).size() - 1);
        assertTrue(toolMessage.content().contains("\"ok\":false"));
        assertTrue(toolMessage.content().contains("kaboom"));
    }

    @Test
    void invalidToolArgumentsJsonIsReportedToModel(@TempDir Path dir) {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "echo", "not-json"))))
                .then(new ModelResponse("done", List.of()));
        ToolRegistry registry = registry(dir, tool("echo", PermissionLevel.OBSERVE, args -> ToolResult.ok(new JsonPrimitive("x"))));
        AgentRuntime runtime = new AgentRuntime(model, registry, 3, "sys");
        AgentTurnResult result = runtime.run(List.of(), "q", PermissionLevel.OBSERVE, new AtomicBoolean(false), null);
        assertNull(result.error());
        assertEquals("done", result.content());
        AgentMessage toolMessage = model.requests.get(1).get(model.requests.get(1).size() - 1);
        assertTrue(toolMessage.content().contains("\"ok\":false"));
    }

    @Test
    void stopsAtMaxToolRounds(@TempDir Path dir) {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "echo", "{}"))))
                .then(new ModelResponse(null, List.of(new ToolCall("c2", "echo", "{}"))))
                .then(new ModelResponse(null, List.of(new ToolCall("c3", "echo", "{}"))));
        ToolRegistry registry = registry(dir, tool("echo", PermissionLevel.OBSERVE, args -> ToolResult.ok(new JsonPrimitive("ok"))));
        AgentRuntime runtime = new AgentRuntime(model, registry, 2, "sys");
        AgentTurnResult result = runtime.run(List.of(), "q", PermissionLevel.OBSERVE, new AtomicBoolean(false), null);
        assertNotNull(result.error());
        assertTrue(result.error().contains("最大工具调用轮数"));
        assertEquals(2, result.toolCalls().size());
        assertEquals(3, model.requests.size());
    }

    @Test
    void maxToolRoundsZeroMeansUnlimited(@TempDir Path dir) {
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(new ToolCall("c1", "echo", "{}"))))
                .then(new ModelResponse(null, List.of(new ToolCall("c2", "echo", "{}"))))
                .then(new ModelResponse(null, List.of(new ToolCall("c3", "echo", "{}"))))
                .then(new ModelResponse(null, List.of(new ToolCall("c4", "echo", "{}"))))
                .then(new ModelResponse("done", List.of()));
        ToolRegistry registry = registry(dir, tool("echo", PermissionLevel.OBSERVE,
                args -> ToolResult.ok(new JsonPrimitive("ok"))));
        AgentRuntime runtime = new AgentRuntime(model, registry, 0, "sys");
        AgentTurnResult result = runtime.run(List.of(), "q", PermissionLevel.OBSERVE,
                new AtomicBoolean(false), null);
        assertNull(result.error());
        assertEquals("done", result.content());
        assertEquals(4, result.toolCalls().size());
        assertEquals(5, model.requests.size());
    }

    @Test
    void promptOverridesStaleLimitAndCapabilityClaims() {
        String prompt = KeiPrompt.systemPrompt();
        assertTrue(prompt.contains("no fixed tool-call round limit"));
        assertTrue(prompt.contains("Ignore outdated claims"));
        assertTrue(prompt.contains("earlier conversation messages"));
    }

    @Test
    void preCancelledRunDoesNotCallModel(@TempDir Path dir) {
        FakeModel model = new FakeModel().then(new ModelResponse("never", List.of()));
        AgentRuntime runtime = new AgentRuntime(model, registry(dir), 3, "sys");
        AgentTurnResult result = runtime.run(List.of(), "q", PermissionLevel.OBSERVE, new AtomicBoolean(true), null);
        assertTrue(result.cancelled());
        assertTrue(model.requests.isEmpty());
    }

    @Test
    void cancellationAfterFirstModelResponseStopsBeforeTools(@TempDir Path dir) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        FakeModel model = new FakeModel().then(new ModelResponse(null, List.of(new ToolCall("c1", "echo", "{}"))));
        model.afterFirst = () -> cancelled.set(true);
        AtomicInteger executed = new AtomicInteger();
        ToolRegistry registry = registry(dir, tool("echo", PermissionLevel.OBSERVE, args -> {
            executed.incrementAndGet();
            return ToolResult.ok(new JsonPrimitive("ok"));
        }));
        AgentRuntime runtime = new AgentRuntime(model, registry, 3, "sys");
        AgentTurnResult result = runtime.run(List.of(), "q", PermissionLevel.OBSERVE, cancelled, null);
        assertTrue(result.cancelled());
        assertEquals(0, executed.get());
        assertEquals(1, model.requests.size());
    }

    @Test
    void modelErrorReturnsErrorResult(@TempDir Path dir) {
        FakeModel model = new FakeModel().thenThrow(new AgentException("server exploded"));
        AgentRuntime runtime = new AgentRuntime(model, registry(dir), 3, "sys");
        AgentTurnResult result = runtime.run(List.of(), "q", PermissionLevel.OBSERVE, new AtomicBoolean(false), null);
        assertNotNull(result.error());
        assertTrue(result.error().contains("server exploded"));
        assertFalse(result.cancelled());
    }

    @Test
    void emptyQuestionIsRejectedWithoutModelCall(@TempDir Path dir) {
        FakeModel model = new FakeModel().then(new ModelResponse("never", List.of()));
        AgentRuntime runtime = new AgentRuntime(model, registry(dir), 3, "sys");
        AgentTurnResult result = runtime.run(List.of(), "   ", PermissionLevel.OBSERVE, new AtomicBoolean(false), null);
        assertNotNull(result.error());
        assertTrue(model.requests.isEmpty());
    }

    @Test
    void permissionSupplierResolvedForEachToolCall(@TempDir Path dir) {
        java.util.concurrent.atomic.AtomicReference<PermissionLevel> permission =
                new java.util.concurrent.atomic.AtomicReference<>(PermissionLevel.PLAY);
        AtomicInteger executions = new AtomicInteger();
        KeiTool write = new KeiTool() {
            @Override public String name() { return "write"; }
            @Override public String description() { return "write"; }
            @Override public JsonObject inputSchema() { return new JsonObject(); }
            @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
            @Override public ToolResult execute(JsonObject args) {
                executions.incrementAndGet();
                permission.set(PermissionLevel.OBSERVE);
                return ToolResult.ok(new JsonPrimitive("written"));
            }
        };
        FakeModel model = new FakeModel()
                .then(new ModelResponse(null, List.of(
                        new ToolCall("c1", "write", "{}"),
                        new ToolCall("c2", "write", "{}"))))
                .then(new ModelResponse("done", List.of()));
        ToolRegistry registry = registry(dir, write);
        AgentRuntime runtime = new AgentRuntime(model, registry, 3, "sys");
        AgentTurnResult result = runtime.run(List.of(), "q", permission::get, new AtomicBoolean(false), null);
        assertNull(result.error());
        assertEquals(1, executions.get());
        List<AgentMessage> second = model.requests.get(1);
        List<AgentMessage> toolMessages = second.stream().filter(m -> m.role() == AgentMessage.Role.TOOL).toList();
        assertEquals(2, toolMessages.size());
        assertTrue(toolMessages.get(0).content().contains("written"));
        assertTrue(toolMessages.get(1).content().toLowerCase().contains("permission"));
    }
}
