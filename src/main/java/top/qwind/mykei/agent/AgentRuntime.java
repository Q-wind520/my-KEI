package top.qwind.mykei.agent;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolRegistry;
import top.qwind.mykei.tool.ToolResult;

public final class AgentRuntime {
    private final ChatModel model;
    private final ToolRegistry registry;
    private final int maxToolRounds;
    private final String systemPrompt;

    public AgentRuntime(ChatModel model, ToolRegistry registry, int maxToolRounds, String systemPrompt) {
        this.model = model;
        this.registry = registry;
        this.maxToolRounds = Math.max(0, maxToolRounds);
        this.systemPrompt = systemPrompt == null ? "" : systemPrompt;
    }

    public AgentTurnResult run(List<AgentMessage> history, String userMessage, PermissionLevel permission,
                               AtomicBoolean cancelled, AgentListener listener) {
        return run(history, userMessage, () -> permission, cancelled, listener);
    }

    public AgentTurnResult run(List<AgentMessage> history, String userMessage,
                               Supplier<PermissionLevel> permissionSupplier,
                               AtomicBoolean cancelled, AgentListener listener) {
        AgentListener events = listener == null ? AgentListener.NOOP : listener;
        long turnStart = System.nanoTime();
        long firstResponseMs = 0;
        int modelCalls = 0;
        long totalModelNs = 0;
        TokenUsage totalUsage = TokenUsage.ZERO;
        try {
            if (isCancelled(cancelled)) {
                return AgentTurnResult.cancelledResult();
            }
            String question = userMessage == null ? "" : userMessage.trim();
            if (question.isEmpty()) {
                return AgentTurnResult.failure("问题不能为空");
            }

            List<AgentMessage> working = new ArrayList<>();
            working.add(AgentMessage.system(systemPrompt));
            if (history != null) {
                for (AgentMessage message : history) {
                    if (message != null) {
                        working.add(message);
                    }
                }
            }
            working.add(AgentMessage.user(question));

            List<String> trace = new ArrayList<>();
            int toolRounds = 0;
            while (true) {
                if (isCancelled(cancelled)) {
                    return cancelledMetrics(turnStart, firstResponseMs, modelCalls, totalUsage, totalModelNs);
                }
                long callStart = System.nanoTime();
                ModelResponse response = model.complete(working, registry.schemas(), cancelled);
                long callNs = System.nanoTime() - callStart;
                totalModelNs += callNs;
                modelCalls++;
                if (modelCalls == 1) {
                    firstResponseMs = callNs / 1_000_000L;
                }
                if (response != null) {
                    totalUsage = totalUsage.plus(response.usage());
                }
                if (isCancelled(cancelled)) {
                    return cancelledMetrics(turnStart, firstResponseMs, modelCalls, totalUsage, totalModelNs);
                }
                if (response == null) {
                    return failureMetrics("模型没有返回响应", trace, turnStart, firstResponseMs, modelCalls,
                            totalUsage, totalModelNs);
                }
                List<ToolCall> calls = response.toolCalls();
                if (calls.isEmpty()) {
                    String content = response.content() == null ? "" : response.content();
                    notifyAssistant(events, content);
                    return AgentTurnResult.successWithMetrics(content, trace, elapsedMs(turnStart), firstResponseMs,
                            modelCalls, totalUsage, totalModelNs / 1_000_000L);
                }
                if (maxToolRounds > 0 && toolRounds >= maxToolRounds) {
                    return failureMetrics("已达到最大工具调用轮数（" + maxToolRounds + "），已停止继续调用工具。", trace,
                            turnStart, firstResponseMs, modelCalls, totalUsage, totalModelNs);
                }
                toolRounds++;
                working.add(AgentMessage.assistantToolCalls(response.content(), calls));
                List<Path> pendingImages = new ArrayList<>();
                for (ToolCall call : calls) {
                    if (isCancelled(cancelled)) {
                        return cancelledMetrics(turnStart, firstResponseMs, modelCalls, totalUsage, totalModelNs);
                    }
                    notifyToolCall(events, call);
                    ToolResult result = executeTool(call, permissionSupplier, cancelled);
                    trace.add(call.name());
                    working.add(AgentMessage.tool(call.id(), call.name(), result.toJson()));
                    if (result.images() != null && !result.images().isEmpty()) {
                        pendingImages.addAll(result.images());
                    }
                    notifyToolResult(events, call.name(), result);
                }
                if (!pendingImages.isEmpty()) {
                    working.add(AgentMessage.userWithImages(
                            "The attached image(s) were captured by the screen.screenshot tool "
                                    + "(the KEI OS overlay is excluded). Use the image(s) together with the "
                                    + "tool results above to describe or answer what the player sees.",
                            pendingImages));
                }
            }
        } catch (AgentException e) {
            if (isCancelled(cancelled)) {
                return cancelledMetrics(turnStart, firstResponseMs, modelCalls, totalUsage, totalModelNs);
            }
            String message = e.getMessage() == null ? "Agent 请求失败" : e.getMessage();
            notifyError(events, message);
            return failureMetrics(message, List.of(), turnStart, firstResponseMs, modelCalls, totalUsage, totalModelNs);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            notifyError(events, message);
            return failureMetrics(message, List.of(), turnStart, firstResponseMs, modelCalls, totalUsage, totalModelNs);
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    private static AgentTurnResult cancelledMetrics(long turnStart, long firstResponseMs, int modelCalls,
                                                   TokenUsage usage, long modelNs) {
        return AgentTurnResult.cancelledWithMetrics(elapsedMs(turnStart), firstResponseMs, modelCalls,
                usage, modelNs / 1_000_000L);
    }

    private static AgentTurnResult failureMetrics(String error, List<String> trace, long turnStart,
                                                  long firstResponseMs, int modelCalls, TokenUsage usage,
                                                  long modelNs) {
        return AgentTurnResult.failureWithMetrics(error, trace, elapsedMs(turnStart), firstResponseMs, modelCalls,
                usage, modelNs / 1_000_000L);
    }

    private ToolResult executeTool(ToolCall call, Supplier<PermissionLevel> permissionSupplier, AtomicBoolean cancelled) {
        String raw = call.argumentsJson();
        JsonObject args;
        if (raw == null || raw.isBlank()) {
            args = new JsonObject();
        } else {
            try {
                JsonElement parsed = JsonParser.parseString(raw);
                if (parsed == null || !parsed.isJsonObject()) {
                    return ToolResult.error("工具参数必须是 JSON 对象");
                }
                args = parsed.getAsJsonObject();
            } catch (Exception e) {
                return ToolResult.error("工具参数不是有效 JSON: " + e.getMessage());
            }
        }
        PermissionLevel permission = permissionSupplier == null ? null : permissionSupplier.get();
        return registry.execute(call.name(), args, permission, () -> isCancelled(cancelled));
    }

    private static boolean isCancelled(AtomicBoolean cancelled) {
        return cancelled != null && cancelled.get();
    }

    private static void notifyToolCall(AgentListener listener, ToolCall call) {
        try {
            listener.onToolCall(call);
        } catch (RuntimeException ignored) {
        }
    }

    private static void notifyToolResult(AgentListener listener, String name, ToolResult result) {
        try {
            listener.onToolResult(name, result);
        } catch (RuntimeException ignored) {
        }
    }

    private static void notifyAssistant(AgentListener listener, String content) {
        try {
            listener.onAssistantMessage(content);
        } catch (RuntimeException ignored) {
        }
    }

    private static void notifyError(AgentListener listener, String message) {
        try {
            listener.onError(message);
        } catch (RuntimeException ignored) {
        }
    }
}
