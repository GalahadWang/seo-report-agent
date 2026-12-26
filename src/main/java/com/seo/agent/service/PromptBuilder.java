package com.seo.agent.service;

import com.seo.agent.dto.KeywordDiff;
import com.seo.agent.dto.MetricDelta;
import com.seo.agent.dto.PeriodComparison;
import com.seo.agent.dto.Top10Change;
import com.seo.agent.dto.TrackedKeyword;
import com.seo.agent.dto.TrendPoint;
import com.seo.agent.enums.SectionKey;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 按章节和语言选模板，只填 MetricService 已经算好的数字。
 * 模板里出现的每个指标都来自代码，避免模型自己做除法或比较。
 */
@Component
public class PromptBuilder {

    private final MetricService metricService;
    private final SectionOutputParser sectionOutputParser;

    public PromptBuilder(MetricService metricService, SectionOutputParser sectionOutputParser) {
        this.metricService = metricService;
        this.sectionOutputParser = sectionOutputParser;
    }

    public String build(Long clientId, LocalDate statMonth, String language, SectionKey sectionKey) {
        String lang = normalizeLanguage(language);
        LocalDate month = statMonth.withDayOfMonth(1);
        PeriodComparison mom = metricService.monthOverMonth(clientId, month);
        PeriodComparison yoy = metricService.yearOverYear(clientId, month);
        List<Top10Change> top10Changes = metricService.top10Changes(clientId, month);
        KeywordDiff keywordDiff = metricService.keywordChanges(clientId, month);
        List<TrendPoint> trend = metricService.trend(clientId, month, 12);

        Map<String, String> values = new LinkedHashMap<>();
        values.put("clientId", String.valueOf(clientId));
        values.put("statMonth", month.toString());
        putDelta(values, "traffic", mom.getOrganicTraffic());
        putDelta(values, "keywords", mom.getOrganicKeywords());
        putDelta(values, "top10", mom.getTop10Keywords());
        putDelta(values, "backlinks", mom.getBacklinks());
        putDelta(values, "referring", mom.getReferringDomains());
        values.put("trafficYoyBaseline", text(yoy.getOrganicTraffic().getBaseline()));
        values.put("trafficYoyRate", rate(yoy.getOrganicTraffic().getChangeRate()));
        values.put("trafficMomRate", rate(mom.getOrganicTraffic().getChangeRate()));
        values.put("top10Changes", formatTop10(top10Changes, lang));
        values.put("keywordChanges", formatKeywordDiff(keywordDiff, lang));
        values.put("trend", formatTrend(trend, lang));

        String template = read("prompts/" + lang + "/" + fileName(sectionKey));
        String filled = fill(template, values);
        if (filled.contains("{{")) {
            throw new IllegalStateException("模板仍有未填充的占位符: " + sectionKey + " / " + lang);
        }

        return read("prompts/style-guide.md")
                + "\n\n"
                + filled
                + "\n\n"
                + sectionOutputParser.formatInstructions();
    }

    private static void putDelta(Map<String, String> values, String prefix, MetricDelta delta) {
        values.put(prefix + "Current", text(delta.getCurrent()));
        values.put(prefix + "Baseline", text(delta.getBaseline()));
        values.put(prefix + "MomRate", rate(delta.getChangeRate()));
    }

    private static String formatTop10(List<Top10Change> changes, String lang) {
        if (changes.isEmpty()) {
            return "zh".equals(lang) ? "无前 10 名变化。" : "No top 10 changes.";
        }
        return changes.stream()
                .map(change -> "- " + change.getKeyword()
                        + " | " + change.getMove()
                        + " | previous=" + text(change.getPreviousPosition())
                        + " current=" + text(change.getCurrentPosition())
                        + " | previousUrl=" + text(change.getPreviousUrl()))
                .collect(Collectors.joining("\n"));
    }

    private static String formatKeywordDiff(KeywordDiff diff, String lang) {
        String gained = formatTracked(diff.getGained());
        String lost = formatTracked(diff.getLost());
        if ("zh".equals(lang)) {
            return "新增：\n" + gained + "\n丢失：\n" + lost;
        }
        return "Gained:\n" + gained + "\nLost:\n" + lost;
    }

    private static String formatTracked(List<TrackedKeyword> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            return "- none";
        }
        return keywords.stream()
                .map(keyword -> "- " + keyword.getKeyword()
                        + " | position=" + text(keyword.getPosition())
                        + " | url=" + text(keyword.getUrl()))
                .collect(Collectors.joining("\n"));
    }

    private static String formatTrend(List<TrendPoint> trend, String lang) {
        if (trend.isEmpty()) {
            return "zh".equals(lang) ? "无趋势数据。" : "No trend data.";
        }
        return trend.stream()
                .map(point -> "- " + point.getMonth() + " | organicTraffic=" + text(point.getOrganicTraffic()))
                .collect(Collectors.joining("\n"));
    }

    private static String fill(String template, Map<String, String> values) {
        String filled = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            filled = filled.replace("{{" + entry.getKey() + "}}", entry.getValue());
        }
        return filled;
    }

    private static String fileName(SectionKey sectionKey) {
        return switch (sectionKey) {
            case OVERVIEW -> "overview.md";
            case KEYWORDS -> "keywords.md";
            case TRAFFIC -> "traffic.md";
            case NEXT_STEPS -> "next-steps.md";
        };
    }

    private static String normalizeLanguage(String language) {
        if ("en".equalsIgnoreCase(language)) {
            return "en";
        }
        if ("zh".equalsIgnoreCase(language)) {
            return "zh";
        }
        throw new IllegalArgumentException("language 只支持 zh 或 en");
    }

    private static String read(String path) {
        try {
            return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("读不到 prompt 文件: " + path, ex);
        }
    }

    private static String text(Object value) {
        return value == null ? "null" : String.valueOf(value);
    }

    private static String rate(BigDecimal value) {
        return value == null ? "null" : value.toPlainString();
    }
}
