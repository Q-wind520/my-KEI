package top.qwind.mykei.agent;

public record TokenUsage(int promptTokens, int completionTokens, int cacheHitTokens, int cacheMissTokens) {
    public static final TokenUsage ZERO = new TokenUsage(0, 0, 0, 0);

    public TokenUsage {
        promptTokens = Math.max(0, promptTokens);
        completionTokens = Math.max(0, completionTokens);
        cacheHitTokens = Math.max(0, cacheHitTokens);
        cacheMissTokens = Math.max(0, cacheMissTokens);
    }

    public TokenUsage plus(TokenUsage other) {
        if (other == null) {
            return this;
        }
        return new TokenUsage(
                promptTokens + other.promptTokens,
                completionTokens + other.completionTokens,
                cacheHitTokens + other.cacheHitTokens,
                cacheMissTokens + other.cacheMissTokens);
    }
}
