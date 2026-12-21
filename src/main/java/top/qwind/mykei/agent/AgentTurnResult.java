package top.qwind.mykei.agent;

import java.util.List;

public final class AgentTurnResult {
    private final String content;
    private final boolean cancelled;
    private final String error;
    private final List<String> toolCalls;
    private final long durationMs;
    private final long firstResponseMs;
    private final int modelCalls;
    private final TokenUsage usage;
    private final long modelDurationMs;

    private AgentTurnResult(String content, boolean cancelled, String error, List<String> toolCalls,
                            long durationMs, long firstResponseMs, int modelCalls, TokenUsage usage,
                            long modelDurationMs) {
        this.content = content;
        this.cancelled = cancelled;
        this.error = error;
        this.toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
        this.durationMs = Math.max(0, durationMs);
        this.firstResponseMs = Math.max(0, firstResponseMs);
        this.modelCalls = Math.max(0, modelCalls);
        this.usage = usage == null ? TokenUsage.ZERO : usage;
        this.modelDurationMs = Math.max(0, modelDurationMs);
    }

    public static AgentTurnResult success(String content, List<String> toolCalls) {
        return successWithMetrics(content, toolCalls, 0, 0, 0, TokenUsage.ZERO, 0);
    }

    public static AgentTurnResult successWithMetrics(String content, List<String> toolCalls,
                                                     long durationMs, long firstResponseMs, int modelCalls,
                                                     TokenUsage usage, long modelDurationMs) {
        return new AgentTurnResult(content == null ? "" : content, false, null, toolCalls,
                durationMs, firstResponseMs, modelCalls, usage, modelDurationMs);
    }

    public static AgentTurnResult cancelledResult() {
        return cancelledWithMetrics(0, 0, 0, TokenUsage.ZERO, 0);
    }

    public static AgentTurnResult cancelledWithMetrics(long durationMs, long firstResponseMs, int modelCalls,
                                                       TokenUsage usage, long modelDurationMs) {
        return new AgentTurnResult("", true, null, List.of(),
                durationMs, firstResponseMs, modelCalls, usage, modelDurationMs);
    }

    public static AgentTurnResult failure(String error, List<String> toolCalls) {
        return failureWithMetrics(error, toolCalls, 0, 0, 0, TokenUsage.ZERO, 0);
    }

    public static AgentTurnResult failure(String error) {
        return failure(error, List.of());
    }

    public static AgentTurnResult failureWithMetrics(String error, List<String> toolCalls,
                                                     long durationMs, long firstResponseMs, int modelCalls,
                                                     TokenUsage usage, long modelDurationMs) {
        return new AgentTurnResult("", false, error == null ? "Unknown error" : error, toolCalls,
                durationMs, firstResponseMs, modelCalls, usage, modelDurationMs);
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

    public long durationMs() {
        return durationMs;
    }

    public long firstResponseMs() {
        return firstResponseMs;
    }

    public int modelCalls() {
        return modelCalls;
    }

    public TokenUsage usage() {
        return usage;
    }

    public long modelDurationMs() {
        return modelDurationMs;
    }
}
