package com.seo.agent.mcp;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class McpToolConfig {

    @Bean
    public ToolCallbackProvider seoMcpToolCallbacks(SeoMcpTools seoMcpTools) {
        return MethodToolCallbackProvider.builder().toolObjects(seoMcpTools).build();
    }
}
