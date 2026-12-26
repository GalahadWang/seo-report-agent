package com.seo.agent.service;

import com.seo.agent.dto.KeywordDiff;
import com.seo.agent.dto.MetricDelta;
import com.seo.agent.dto.PeriodComparison;
import com.seo.agent.dto.Top10Change;
import com.seo.agent.dto.TrackedKeyword;
import com.seo.agent.dto.TrendPoint;
import com.seo.agent.enums.RankMove;
import com.seo.agent.enums.SectionKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PromptBuilderTest {

    private static final LocalDate SEPTEMBER = LocalDate.of(2026, 9, 1);

    private PromptBuilder promptBuilder;

    @BeforeEach
    void setUp() {
        MetricService metricService = mock(MetricService.class);
        when(metricService.monthOverMonth(1L, SEPTEMBER)).thenReturn(comparison(
                SEPTEMBER, LocalDate.of(2026, 8, 1), 7000, 10000, "-0.3000"));
        when(metricService.yearOverYear(1L, SEPTEMBER)).thenReturn(comparison(
                SEPTEMBER, LocalDate.of(2025, 9, 1), 7000, 9600, "-0.2708"));
        when(metricService.top10Changes(1L, SEPTEMBER)).thenReturn(List.of(droppedKeyword()));
        when(metricService.keywordChanges(1L, SEPTEMBER)).thenReturn(lostKeyword());
        when(metricService.trend(1L, SEPTEMBER, 12)).thenReturn(List.of(trendPoint()));
        promptBuilder = new PromptBuilder(metricService, new SectionOutputParser());
    }

    @Test
    void overviewPromptContainsComputedTrafficAndDoesNotAskTheModelToCalculate() {
        String prompt = promptBuilder.build(1L, SEPTEMBER, "zh", SectionKey.OVERVIEW);

        assertThat(prompt).contains("7000");
        assertThat(prompt).contains("10000");
        assertThat(prompt).contains("-0.3000");
        assertThat(prompt).contains("-0.2708");
        assertThat(prompt).contains("不要自己计算");
        assertThat(prompt).contains("总体概览");
        assertThat(prompt).doesNotContain("{{");
        assertThat(prompt).contains("JSON");
    }

    @Test
    void englishOverviewPromptUsesEnglishTemplate() {
        String prompt = promptBuilder.build(1L, SEPTEMBER, "en", SectionKey.OVERVIEW);

        assertThat(prompt).contains("Overview");
        assertThat(prompt).contains("Do not calculate anything");
        assertThat(prompt).contains("7000");
        assertThat(prompt).doesNotContain("{{");
    }

    @Test
    void keywordPromptUsesPreviousUrlFromComputedChanges() {
        String prompt = promptBuilder.build(1L, SEPTEMBER, "zh", SectionKey.KEYWORDS);

        assertThat(prompt).contains("博客排名因素");
        assertThat(prompt).contains("/blog/guide-c");
        assertThat(prompt).contains("DROPPED");
        assertThat(prompt).doesNotContain("{{");
    }

    private static PeriodComparison comparison(
            LocalDate month, LocalDate baselineMonth, int current, int baseline, String rate) {
        PeriodComparison comparison = new PeriodComparison();
        comparison.setClientId(1L);
        comparison.setStatMonth(month);
        comparison.setBaselineMonth(baselineMonth);
        MetricDelta traffic = delta(current, baseline, rate);
        comparison.setOrganicTraffic(traffic);
        comparison.setOrganicKeywords(delta(760, 800, "-0.0500"));
        comparison.setTop10Keywords(delta(36, 40, "-0.1000"));
        comparison.setBacklinks(delta(400, 400, "0.0000"));
        comparison.setReferringDomains(delta(100, 100, "0.0000"));
        return comparison;
    }

    private static MetricDelta delta(int current, int baseline, String rate) {
        MetricDelta delta = new MetricDelta();
        delta.setCurrent(current);
        delta.setBaseline(baseline);
        delta.setChangeRate(new BigDecimal(rate));
        return delta;
    }

    private static Top10Change droppedKeyword() {
        Top10Change change = new Top10Change();
        change.setKeyword("博客排名因素");
        change.setMove(RankMove.DROPPED);
        change.setPreviousPosition(5);
        change.setCurrentPosition(null);
        change.setPreviousUrl("/blog/guide-c");
        return change;
    }

    private static KeywordDiff lostKeyword() {
        TrackedKeyword keyword = new TrackedKeyword();
        keyword.setKeyword("博客排名因素");
        keyword.setPosition(5);
        keyword.setUrl("/blog/guide-c");
        KeywordDiff diff = new KeywordDiff();
        diff.getLost().add(keyword);
        return diff;
    }

    private static TrendPoint trendPoint() {
        TrendPoint point = new TrendPoint();
        point.setMonth(SEPTEMBER);
        point.setOrganicTraffic(7000);
        return point;
    }
}
