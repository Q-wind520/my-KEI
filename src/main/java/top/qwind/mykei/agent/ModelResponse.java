package top.qwind.mykei.agent;

import java.util.List;

public record ModelResponse(String content, List<ToolCall> toolCalls) {
    public ModelResponse {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }
}
