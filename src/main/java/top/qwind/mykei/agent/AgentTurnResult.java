package top.qwind.mykei.agent;

import java.util.List;

public final class AgentTurnResult {
    private final String content;
    private final boolean cancelled;
    private final String error;
    private final List<String> toolCalls;

    private AgentTurnResult(String content, boolean cancelled, String error, List<String> toolCalls) {
        this.content = content;
        this.cancelled = cancelled;
        this.error = error;
        this.toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public static AgentTurnResult success(String content, List<String> toolCalls) {
        return new AgentTurnResult(content == null ? "" : content, false, null, toolCalls);
    }

    public static AgentTurnResult cancelledResult() {
        return new AgentTurnResult("", true, null, List.of());
    }

    public static AgentTurnResult failure(String error, List<String> toolCalls) {
        return new AgentTurnResult("", false, error == null ? "Unknown error" : error, toolCalls);
    }

    public static AgentTurnResult failure(String error) {
        return failure(error, List.of());
    }

    public boolean ok() {
        return error == null && !cancelled;
    }

    public String content() {
        return content;
    }

    public boolean cancelled() {
        return cancelled;
    }

    public String error() {
        return error;
    }

    public List<String> toolCalls() {
        return toolCalls;
    }
}
