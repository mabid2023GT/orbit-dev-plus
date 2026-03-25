package com.orbitdev.shared.agent;

public record AgentResponse(
        String content,
        int inputTokens,
        int outputTokens,
        int totalTokens,
        int cacheCreationInputTokens,
        int cacheReadInputTokens,
        String stopReason
) {
    public boolean wasTruncated() {
        return "max_tokens".equals(stopReason);
    }
}
