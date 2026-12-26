package com.seo.agent.client;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;

/**
 * 把 ChatClient 的一次调用收成 ModelReply。token 在 chatResponse 的 metadata 里，只取 content 会丢掉用量。
 */
final class ChatClientSupport {

    private ChatClientSupport() {
    }

    static ModelReply call(ChatClient chatClient, String prompt, ChatOptions.Builder<?> options, String fallbackModel) {
        long startedAt = System.nanoTime();
        ChatResponse response = chatClient.prompt()
                .user(prompt)
                .options(options)
                .call()
                .chatResponse();
        long latencyMillis = (System.nanoTime() - startedAt) / 1_000_000;
        if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
            throw new IllegalStateException(fallbackModel + " 没有返回内容");
        }
        Usage usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
        int promptTokens = usage == null || usage.getPromptTokens() == null ? 0 : usage.getPromptTokens();
        int completionTokens = usage == null || usage.getCompletionTokens() == null ? 0 : usage.getCompletionTokens();
        String model = response.getMetadata() == null || response.getMetadata().getModel() == null
                ? fallbackModel
                : response.getMetadata().getModel();
        return new ModelReply(
                response.getResult().getOutput().getText(),
                model,
                promptTokens,
                completionTokens,
                latencyMillis);
    }

    static String keyOrPlaceholder(String apiKey) {
        return apiKey == null || apiKey.isBlank() ? "local-dev-placeholder" : apiKey;
    }
}
