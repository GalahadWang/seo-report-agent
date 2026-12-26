package com.seo.agent.client;

import com.seo.agent.config.SeoProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * OpenAI 兼容的备用模型，默认按通义千问的兼容地址配置。英文没配 Claude 时也走这里。
 * HTTP 超时 20 秒：CompletableFuture.orTimeout 不会取消底层请求，真正结束调用靠这里。
 */
@Component
public class BackupModelClient implements ReportModelClient {

    private final ChatClient chatClient;
    private final String model;

    public BackupModelClient(SeoProperties properties) {
        SeoProperties.Model config = properties.getLlm().getBackup();
        this.model = config.getModel();
        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .options(OpenAiChatOptions.builder()
                        .apiKey(ChatClientSupport.keyOrPlaceholder(config.getApiKey()))
                        .baseUrl(config.getBaseUrl())
                        .model(config.getModel())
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
                OpenAiChatOptions.builder().model(model).timeout(Duration.ofSeconds(20)),
                model);
    }
}
