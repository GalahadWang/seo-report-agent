package com.seo.agent.dto;

import java.util.List;

/**
 * 模型按章节返回的结构化文字。数字不在这里，数字留在 MetricService 的结果中。
 */
public record SectionDraft(String title, String content, List<String> highlights) {
}
