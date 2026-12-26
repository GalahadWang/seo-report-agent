package com.seo.agent.service;

import com.seo.agent.dto.SectionDraft;
import com.seo.agent.exception.InvalidSectionOutputException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SectionOutputValidationTest {

    private final SectionOutputParser parser = new SectionOutputParser();
    private final SectionDraftValidator validator = new SectionDraftValidator();

    @Test
    void validJsonConvertsAndPassesValidation() {
        String json = """
                {"title":"总体概览","content":"本月自然流量为 7000，上月为 10000，环比下降 30%。","highlights":["自然流量 7000"]}
                """;

        SectionDraft draft = parser.parse(json);
        validator.validate(draft);

        assertThat(draft.title()).isEqualTo("总体概览");
        assertThat(draft.content()).contains("7000");
        assertThat(draft.highlights()).containsExactly("自然流量 7000");
    }

    @Test
    void malformedJsonThrowsInvalidSectionOutput() {
        assertThatThrownBy(() -> parser.parse("not-json"))
                .isInstanceOf(InvalidSectionOutputException.class)
                .hasMessageContaining("JSON");
    }

    @Test
    void blankTitleFailsValidation() {
        SectionDraft draft = new SectionDraft(" ", "本月自然流量为 7000，上月为 10000，环比下降 30%。", List.of("自然流量 7000"));

        assertThatThrownBy(() -> validator.validate(draft))
                .isInstanceOf(InvalidSectionOutputException.class)
                .hasMessageContaining("title");
    }

    @Test
    void shortContentFailsValidation() {
        SectionDraft draft = new SectionDraft("总体概览", "太短", List.of("自然流量 7000"));

        assertThatThrownBy(() -> validator.validate(draft))
                .isInstanceOf(InvalidSectionOutputException.class)
                .hasMessageContaining("content 长度");
    }

    @Test
    void emptyHighlightsFailValidation() {
        SectionDraft draft = new SectionDraft(
                "总体概览",
                "本月自然流量为 7000，上月为 10000，环比下降 30%。",
                List.of());

        assertThatThrownBy(() -> validator.validate(draft))
                .isInstanceOf(InvalidSectionOutputException.class)
                .hasMessageContaining("highlights");
    }
}
