package top.qwind.mykei.client;

import java.util.Objects;
import top.qwind.mykei.agent.AgentTurnResult;
import top.qwind.mykei.session.ChatSession;
import top.qwind.mykei.session.SessionMessage;

public final class KeiMetricsTracker {
    public record TurnStats(int historyMessages, int userMessages, int assistantMessages, int toolMessages,
                            int contextChars, int estimatedContextTokens, int promptTokens, int completionTokens,
                            int cacheHitTokens, int cacheMissTokens, double cacheHitRate, int measuredTurns,
                            double avgDurationMs, double avgTtftMs, double avgTokensPerSecond) {
    }

    private int measuredTurns;
    private long totalDurationMs;
    private long totalTtftMs;
    private long totalModelMs;
    private long totalCompletionTokens;
    private long totalPromptTokens;
    private long totalCacheHit;
    private long totalCacheMiss;

    public synchronized void recordTurn(AgentTurnResult result, int fallbackCompletionChars) {
        if (result == null || result.cancelled()) {
            return;
        }
        if (result.error() != null && result.modelCalls() == 0) {
            return;
        }
        measuredTurns++;
        totalDurationMs += Math.max(0, result.durationMs());
        totalTtftMs += Math.max(0, result.firstResponseMs());
        totalModelMs += Math.max(0, result.modelDurationMs());
        int completion = result.usage().completionTokens();
        if (completion <= 0 && fallbackCompletionChars > 0) {
            completion = Math.max(1, fallbackCompletionChars / 4);
        }
        totalCompletionTokens += completion;
        totalPromptTokens += result.usage().promptTokens();
        totalCacheHit += result.usage().cacheHitTokens();
        totalCacheMiss += result.usage().cacheMissTokens();
    }

    public synchronized void reset() {
        measuredTurns = 0;
        totalDurationMs = 0;
        totalTtftMs = 0;
        totalModelMs = 0;
        totalCompletionTokens = 0;
        totalPromptTokens = 0;
        totalCacheHit = 0;
        totalCacheMiss = 0;
    }

    public synchronized TurnStats stats(ChatSession session, String systemPrompt) {
        int userMessages = 0;
        int assistantMessages = 0;
        int toolMessages = 0;
        int contextChars = 0;
        if (session != null) {
            for (SessionMessage message : session.messages()) {
                if (SessionMessage.ROLE_USER.equals(message.role())) {
                    userMessages++;
                    contextChars += Objects.toString(message.content(), "").length();
                } else if (SessionMessage.ROLE_ASSISTANT.equals(message.role())) {
                    assistantMessages++;
                    contextChars += Objects.toString(message.content(), "").length();
                } else if (SessionMessage.ROLE_TOOL.equals(message.role())) {
                    toolMessages++;
                }
            }
        }
        int systemChars = systemPrompt == null ? 0 : systemPrompt.length();
        int estimatedTokens = (int) Math.ceil((contextChars + systemChars) / 4.0);
        long promptDenominator = totalCacheHit + totalCacheMiss;
        double cacheHitRate = promptDenominator > 0
                ? totalCacheHit / (double) promptDenominator
                : (totalPromptTokens > 0 ? totalCacheHit / (double) totalPromptTokens : 0.0);
        double avgDuration = measuredTurns > 0 ? totalDurationMs / (double) measuredTurns : 0.0;
        double avgTtft = measuredTurns > 0 ? totalTtftMs / (double) measuredTurns : 0.0;
        double avgTokensPerSecond = totalModelMs > 0
                ? totalCompletionTokens / (totalModelMs / 1000.0)
                : 0.0;
        return new TurnStats(
                userMessages + assistantMessages,
                userMessages,
                assistantMessages,
                toolMessages,
                contextChars,
                estimatedTokens,
                (int) Math.min(Integer.MAX_VALUE, totalPromptTokens),
                (int) Math.min(Integer.MAX_VALUE, totalCompletionTokens),
                (int) Math.min(Integer.MAX_VALUE, totalCacheHit),
                (int) Math.min(Integer.MAX_VALUE, totalCacheMiss),
                cacheHitRate,
                measuredTurns,
                avgDuration,
                avgTtft,
                avgTokensPerSecond);
    }
}
