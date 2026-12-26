package com.seo.agent.client;

import com.seo.agent.config.SeoProperties;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 英文可选模型。没配 CLAUDE_API_KEY 时这个客户端仍会创建，但路由不会选它。
 * HTTP 超时 20 秒：CompletableFuture.orTimeout 不会取消底层请求，真正结束调用靠这里。
 */
@Component
public class ClaudeClient implements ReportModelClient {

    private final ChatClient chatClient;
    private final String model;

    public ClaudeClient(SeoProperties properties) {
        SeoProperties.Model config = properties.getLlm().getClaude();
        this.model = config.getModel();
        AnthropicChatModel chatModel = AnthropicChatModel.builder()
                .options(AnthropicChatOptions.builder()
                        .apiKey(ChatClientSupport.keyOrPlaceholder(config.getApiKey()))
                        .baseUrl(config.getBaseUrl())
                        .model(config.getModel())
                        .maxTokens(4096)
                        .timeout(Duration.ofSeconds(20))
                        .build())
                .build();
        this.chatClient = ChatClient.create(chatModel);
    }

    @Override
    public String name() {
        return model;
    }

    @Override
    public ModelReply generate(String prompt) {
        return ChatClientSupport.call(
                chatClient,
                prompt,
                AnthropicChatOptions.builder().model(model).maxTokens(4096).timeout(Duration.ofSeconds(20)),
                model);
    }
}
