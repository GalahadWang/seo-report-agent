package com.seo.agent.dto;

/**
 * MCP 列出客户时返回的摘要。Agent 先拿到客户 ID，再查指标。
 */
public record ClientSummary(Long id, String name, String reportLanguage) {
}
