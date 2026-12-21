package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.agent.AgentTurnResult;
import top.qwind.mykei.agent.TokenUsage;
import top.qwind.mykei.session.ChatSession;

class KeiMetricsTrackerTest {
    @Test
    void accumulatesUsageTimingAndBuildsContextStats() {
        ChatSession session = ChatSession.create("chat-test", 1L);
        session.addUser("hello", 10L);
        session.addAssistant("world!", 20L);
        session.addTool("player.state", "ok", 30L);
        session.addUser("again", 40L);
        session.addAssistant("answer", 50L);
        String systemPrompt = "system prompt text"; // length 18

        KeiMetricsTracker tracker = new KeiMetricsTracker();
        AgentTurnResult first = AgentTurnResult.successWithMetrics("hello world", List.of("player.state"),
                1000, 300, 2, new TokenUsage(100, 20, 80, 20), 500);
        AgentTurnResult second = AgentTurnResult.successWithMetrics("second answer", List.of(),
                2000, 500, 1, new TokenUsage(200, 40, 100, 100), 1500);
        tracker.recordTurn(first, 11);
        tracker.recordTurn(second, 13);

        KeiMetricsTracker.TurnStats stats = tracker.stats(session, systemPrompt);
        assertEquals(4, stats.historyMessages());
        assertEquals(2, stats.userMessages());
        assertEquals(2, stats.assistantMessages());
        assertEquals(1, stats.toolMessages());
        int contextChars = "hello".length() + "world!".length() + "again".length() + "answer".length();
        assertEquals(contextChars, stats.contextChars());
        assertEquals((int) Math.ceil((contextChars + systemPrompt.length()) / 4.0), stats.estimatedContextTokens());
        assertEquals(300, stats.promptTokens());
        assertEquals(60, stats.completionTokens());
        assertEquals(180, stats.cacheHitTokens());
        assertEquals(120, stats.cacheMissTokens());
        assertEquals(0.6, stats.cacheHitRate(), 1e-6);
        assertEquals(2, stats.measuredTurns());
        assertEquals(1500.0, stats.avgDurationMs(), 1e-6);
        assertEquals(400.0, stats.avgTtftMs(), 1e-6);
        assertEquals(30.0, stats.avgTokensPerSecond(), 1e-6);
    }

    @Test
    void fallsBackToCharacterTokensAndSkipsUnmeasuredResults() {
        ChatSession session = ChatSession.create("chat-test", 1L);
        session.addUser("q", 10L);
        session.addAssistant("a", 20L);
        KeiMetricsTracker tracker = new KeiMetricsTracker();
        tracker.recordTurn(AgentTurnResult.successWithMetrics("fallback answer of 40 characters!!!!!!", List.of(),
                1000, 200, 1, TokenUsage.ZERO, 1000), 40);
        tracker.recordTurn(AgentTurnResult.cancelledWithMetrics(
                500, 100, 1, new TokenUsage(50, 10, 5, 5), 500), 0);
        tracker.recordTurn(AgentTurnResult.failure("no model call"), 0);

        KeiMetricsTracker.TurnStats stats = tracker.stats(session, "");
        assertEquals(1, stats.measuredTurns());
        assertEquals(10, stats.completionTokens());
        assertEquals(10.0, stats.avgTokensPerSecond(), 1e-6);
        assertEquals(1000.0, stats.avgDurationMs(), 1e-6);
        assertEquals(200.0, stats.avgTtftMs(), 1e-6);
        assertEquals(0.0, stats.cacheHitRate(), 1e-6);
        tracker.reset();
        KeiMetricsTracker.TurnStats reset = tracker.stats(session, "");
        assertEquals(0, reset.measuredTurns());
        assertEquals(0.0, reset.avgTokensPerSecond(), 1e-6);
        assertEquals(2, reset.historyMessages());
    }
}
