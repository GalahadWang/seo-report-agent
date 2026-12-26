package com.seo.agent.service;

import com.seo.agent.dto.SectionDraft;
import com.seo.agent.exception.InvalidSectionOutputException;
import org.springframework.stereotype.Component;

/**
 * 结构化对象还要再验一遍。模型即使返回了 JSON，空字段或过短正文也不能进入报告。
 */
@Component
public class SectionDraftValidator {

    static final int MIN_CONTENT_LENGTH = 20;
    static final int MAX_CONTENT_LENGTH = 2000;

    public void validate(SectionDraft draft) {
        if (draft == null) {
            throw new InvalidSectionOutputException("章节对象为空");
        }
        if (isBlank(draft.title())) {
            throw new InvalidSectionOutputException("title 不能为空");
        }
        if (isBlank(draft.content())) {
            throw new InvalidSectionOutputException("content 不能为空");
        }
        int length = draft.content().trim().length();
        if (length < MIN_CONTENT_LENGTH || length > MAX_CONTENT_LENGTH) {
            throw new InvalidSectionOutputException(
                    "content 长度必须在 " + MIN_CONTENT_LENGTH + " 到 " + MAX_CONTENT_LENGTH + " 之间");
        }
        if (draft.highlights() == null || draft.highlights().isEmpty()) {
            throw new InvalidSectionOutputException("highlights 不能为空");
        }
        for (String highlight : draft.highlights()) {
            if (isBlank(highlight)) {
                throw new InvalidSectionOutputException("highlights 中不能有空项");
            }
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
