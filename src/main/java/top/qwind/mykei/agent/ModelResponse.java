package top.qwind.mykei.agent;

import java.util.List;

public record ModelResponse(String content, List<ToolCall> toolCalls, TokenUsage usage) {
    public ModelResponse {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
        usage = usage == null ? TokenUsage.ZERO : usage;
    }

    public ModelResponse(String content, List<ToolCall> toolCalls) {
        this(content, toolCalls, TokenUsage.ZERO);
    }
}
