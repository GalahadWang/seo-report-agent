package com.seo.agent.service;

import com.seo.agent.dto.SectionDraft;
import com.seo.agent.exception.InvalidSectionOutputException;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Component;

/**
 * 用 Spring AI 的 BeanOutputConverter 把模型文本转成 SectionDraft。
 * 这和 ChatClient.entity() 是同一套结构化输出，只是解析发生在统一模型接口返回之后，mock 也能走同一条路。
 */
@Component
public class SectionOutputParser {

    private final BeanOutputConverter<SectionDraft> converter = new BeanOutputConverter<>(SectionDraft.class);

    public String formatInstructions() {
        return converter.getFormat();
    }

    public SectionDraft parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidSectionOutputException("模型没有返回内容");
        }
        try {
            SectionDraft draft = converter.convert(raw);
            if (draft == null) {
                throw new InvalidSectionOutputException("结构化输出为空");
            }
            return draft;
        } catch (InvalidSectionOutputException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new InvalidSectionOutputException("模型返回的 JSON 无法转成章节对象", ex);
        }
    }
}
