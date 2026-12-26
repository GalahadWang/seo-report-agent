package com.seo.agent.client;

/**
 * 一次模型调用的结果。model 记实际应答的模型名，后面降级时调用方靠它判断有没有切走。
 */
public record ModelReply(
        String content,
        String model,
        int promptTokens,
        int completionTokens,
        long latencyMillis) {
}
