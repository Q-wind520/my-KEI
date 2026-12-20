package top.qwind.mykei.agent;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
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
        this.maxToolRounds = Math.max(1, maxToolRounds);
        this.systemPrompt = systemPrompt == null ? "" : systemPrompt;
    }

    public AgentTurnResult run(List<AgentMessage> history, String userMessage, PermissionLevel permission,
                               AtomicBoolean cancelled, AgentListener listener) {
        AgentListener events = listener == null ? AgentListener.NOOP : listener;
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
                    return AgentTurnResult.cancelledResult();
                }
                ModelResponse response = model.complete(working, registry.schemas(), cancelled);
                if (isCancelled(cancelled)) {
                    return AgentTurnResult.cancelledResult();
                }
                if (response == null) {
                    return AgentTurnResult.failure("模型没有返回响应", trace);
                }
                List<ToolCall> calls = response.toolCalls();
                if (calls.isEmpty()) {
                    String content = response.content() == null ? "" : response.content();
                    notifyAssistant(events, content);
                    return AgentTurnResult.success(content, trace);
                }
                if (toolRounds >= maxToolRounds) {
                    return AgentTurnResult.failure("已达到最大工具调用轮数（" + maxToolRounds + "），已停止继续调用工具。", trace);
                }
                toolRounds++;
                working.add(AgentMessage.assistantToolCalls(response.content(), calls));
                for (ToolCall call : calls) {
                    if (isCancelled(cancelled)) {
                        return AgentTurnResult.cancelledResult();
                    }
                    notifyToolCall(events, call);
                    ToolResult result = executeTool(call, permission, cancelled);
                    trace.add(call.name());
                    working.add(AgentMessage.tool(call.id(), call.name(), result.toJson()));
                    notifyToolResult(events, call.name(), result);
                }
            }
        } catch (AgentException e) {
            if (isCancelled(cancelled)) {
                return AgentTurnResult.cancelledResult();
            }
            String message = e.getMessage() == null ? "Agent 请求失败" : e.getMessage();
            notifyError(events, message);
            return AgentTurnResult.failure(message);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            notifyError(events, message);
            return AgentTurnResult.failure(message);
        }
    }

    private ToolResult executeTool(ToolCall call, PermissionLevel permission, AtomicBoolean cancelled) {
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
