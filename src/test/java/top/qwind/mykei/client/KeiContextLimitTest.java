package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class KeiContextLimitTest {
    @Test
    void resolvesKnownModelContextLimitsAndFallsBack() {
        assertEquals(128_000, KeiContextLimit.forModel("deepseek-flash"));
        assertEquals(128_000, KeiContextLimit.forModel("deepseek-v4-pro"));
        assertEquals(200_000, KeiContextLimit.forModel("claude-sonnet"));
        assertEquals(1_000_000, KeiContextLimit.forModel("gemini-2.5-pro"));
        assertEquals(128_000, KeiContextLimit.forModel(null));
        assertEquals(128_000, KeiContextLimit.forModel("unknown-local-model"));
        assertEquals(128_000, KeiContextLimit.forModel("gpt-4o-mini"));
    }
}
