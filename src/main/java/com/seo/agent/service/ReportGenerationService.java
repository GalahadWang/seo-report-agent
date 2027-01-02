package com.seo.agent.service;

import com.seo.agent.client.ModelReply;
import com.seo.agent.client.ReportModelClient;
import com.seo.agent.config.ReportExecutorConfig;
import com.seo.agent.config.SeoProperties;
import com.seo.agent.dto.KeywordDiff;
import com.seo.agent.dto.PeriodComparison;
import com.seo.agent.dto.ReportResponse;
import com.seo.agent.dto.SectionDraft;
import com.seo.agent.dto.Top10Change;
import com.seo.agent.dto.TrendPoint;
import com.seo.agent.entity.Report;
import com.seo.agent.entity.ReportSection;
import com.seo.agent.enums.ReportStatus;
import com.seo.agent.enums.SectionKey;
import com.seo.agent.enums.SectionStatus;
import com.seo.agent.exception.InvalidSectionOutputException;
import com.seo.agent.mapper.ReportMapper;
import com.seo.agent.mapper.ReportSectionMapper;
import com.seo.agent.router.ModelRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

/**
 * 生成一份月报：先算数字，再并发写四个章节，最后按章节结果汇总报告状态。
 */
@Service
public class ReportGenerationService {

    private static final Logger log = LoggerFactory.getLogger(ReportGenerationService.class);

    private final MetricService metricService;
    private final PromptBuilder promptBuilder;
    private final ModelRouter modelRouter;
    private final SectionOutputParser sectionOutputParser;
    private final SectionDraftValidator sectionDraftValidator;
    private final ReportMapper reportMapper;
    private final ReportSectionMapper reportSectionMapper;
    private final ThreadPoolTaskExecutor sectionExecutor;
    private final ThreadPoolTaskExecutor modelCallExecutor;
    private final SeoProperties seoProperties;
    private final JsonMapper jsonMapper;

    public ReportGenerationService(
            MetricService metricService,
            PromptBuilder promptBuilder,
            ModelRouter modelRouter,
            SectionOutputParser sectionOutputParser,
            SectionDraftValidator sectionDraftValidator,
            ReportMapper reportMapper,
            ReportSectionMapper reportSectionMapper,
            @Qualifier(ReportExecutorConfig.SECTION_EXECUTOR) ThreadPoolTaskExecutor sectionExecutor,
            @Qualifier(ReportExecutorConfig.MODEL_CALL_EXECUTOR) ThreadPoolTaskExecutor modelCallExecutor,
            SeoProperties seoProperties,
            JsonMapper jsonMapper) {
        this.metricService = metricService;
        this.promptBuilder = promptBuilder;
        this.modelRouter = modelRouter;
        this.sectionOutputParser = sectionOutputParser;
        this.sectionDraftValidator = sectionDraftValidator;
        this.reportMapper = reportMapper;
        this.reportSectionMapper = reportSectionMapper;
        this.sectionExecutor = sectionExecutor;
        this.modelCallExecutor = modelCallExecutor;
        this.seoProperties = seoProperties;
        this.jsonMapper = jsonMapper;
    }

    public ReportResponse generate(Long clientId, String month, String language) {
        LocalDate statMonth = parseMonth(month);
        String lang = normalizeLanguage(language);
        log.info("开始生成报告 clientId={} month={} language={}", clientId, statMonth, lang);

        String metricsJson = snapshotMetrics(clientId, statMonth);
        Report report = new Report();
        report.setClientId(clientId);
        report.setStatMonth(statMonth);
        report.setLanguage(lang);
        report.setStatus(ReportStatus.PENDING);
        report.setMetricsJson(metricsJson);
        report.setCreatedAt(LocalDateTime.now());
        reportMapper.insert(report);
        log.info("已创建 PENDING 报告 id={}", report.getId());

        List<CompletableFuture<ReportSection>> futures = new ArrayList<>();
        for (SectionKey sectionKey : SectionKey.values()) {
            futures.add(CompletableFuture.supplyAsync(
                    () -> generateSection(report.getId(), clientId, statMonth, lang, sectionKey),
                    sectionExecutor));
        }

        List<ReportSection> sections = new ArrayList<>();
        for (CompletableFuture<ReportSection> future : futures) {
            sections.add(future.join());
        }

        ReportStatus status = summarize(sections);
        report.setStatus(status);
        reportMapper.updateById(report);
        log.info("报告生成结束 id={} status={}", report.getId(), status);
        return toResponse(report, sections);
    }

    public ReportResponse get(Long id) {
        Report report = reportMapper.selectById(id);
        if (report == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "报告不存在: " + id);
        }
        return toResponse(report, reportSectionMapper.findByReportId(id));
    }

    private ReportSection generateSection(
            Long reportId, Long clientId, LocalDate statMonth, String language, SectionKey sectionKey) {
        long startedAt = System.nanoTime();
        log.info("开始章节 reportId={} section={}", reportId, sectionKey);
        try {
            String prompt = promptBuilder.build(clientId, statMonth, language, sectionKey);
            ReportModelClient primary = modelRouter.resolve(language);

            Attempt first = callAndValidate(primary, prompt, sectionKey, "主模型第一次");
            if (first.success()) {
                return saveSuccess(reportId, sectionKey, first, 0, startedAt);
            }

            log.warn("章节失败，准备用同一模型重试 reportId={} section={} reason={}",
                    reportId, sectionKey, first.error());
            Attempt retry = callAndValidate(primary, prompt, sectionKey, "主模型重试");
            if (retry.success()) {
                return saveSuccess(reportId, sectionKey, retry, 1, startedAt);
            }

            ReportModelClient backup = modelRouter.resolveBackup(language).orElse(null);
            if (backup != null) {
                log.warn("主模型重试仍失败，切到备用模型 reportId={} section={} backup={}",
                        reportId, sectionKey, backup.name());
                Attempt fallback = callAndValidate(backup, prompt, sectionKey, "备用模型");
                if (fallback.success()) {
                    return saveSuccess(reportId, sectionKey, fallback, 2, startedAt);
                }
                log.error("备用模型也失败 reportId={} section={} reason={}",
                        reportId, sectionKey, fallback.error());
            } else {
                log.error("没有可降级的备用模型 reportId={} section={}", reportId, sectionKey);
            }

            return saveFailed(reportId, sectionKey, primary.name(), backup == null ? 1 : 2, startedAt);
        } catch (RuntimeException ex) {
            // 单章异常只记这一章 FAILED，避免 join 把其他已经成功的章节一起丢掉。
            log.error("章节出现未预期异常 reportId={} section={} error={}",
                    reportId, sectionKey, ex.toString());
            return saveFailed(reportId, sectionKey, "unknown", 0, startedAt);
        }
    }

    /**
     * 单次调用：把模型调用丢进 model-call 池，再用 orTimeout 限制等待时间。
     * 章节线程在 report-section 池里等待，不会占用模型调用线程。
     * orTimeout 只让 Future 失败，不会中断底层 HTTP。所以真实客户端自己也设了 20 秒超时，
     * 到点由 HTTP 客户端结束请求。这里的 orTimeout 负责 mock 或客户端超时失效时，调用方不再继续等。
     */
    private Attempt callAndValidate(ReportModelClient client, String prompt, SectionKey sectionKey, String step) {
        long timeoutMs = seoProperties.getReport().getSectionTimeoutMs();
        log.info("调用模型 step={} section={} model={} timeoutMs={}", step, sectionKey, client.name(), timeoutMs);
        try {
            ModelReply reply = CompletableFuture
                    .supplyAsync(() -> client.generate(prompt), modelCallExecutor)
                    .orTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .join();
            SectionDraft draft = sectionOutputParser.parse(reply.content());
            sectionDraftValidator.validate(draft);
            log.info("章节校验通过 step={} section={} model={}", step, sectionKey, reply.model());
            return Attempt.ok(draft, reply.model());
        } catch (CompletionException ex) {
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            log.warn("模型调用失败 step={} section={} model={} error={}",
                    step, sectionKey, client.name(), cause.toString());
            return Attempt.fail(client.name(), cause.toString());
        } catch (InvalidSectionOutputException ex) {
            log.warn("章节输出不合格 step={} section={} model={} error={}",
                    step, sectionKey, client.name(), ex.getMessage());
            return Attempt.fail(client.name(), ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("模型调用异常 step={} section={} model={} error={}",
                    step, sectionKey, client.name(), ex.toString());
            return Attempt.fail(client.name(), ex.toString());
        }
    }

    private ReportSection saveSuccess(
            Long reportId, SectionKey sectionKey, Attempt attempt, int retryCount, long startedAt) {
        ReportSection section = baseSection(reportId, sectionKey, startedAt);
        section.setTitle(attempt.draft().title());
        section.setContent(attempt.draft().content());
        section.setHighlightsJson(jsonMapper.writeValueAsString(attempt.draft().highlights()));
        section.setModelName(attempt.modelName());
        section.setRetryCount(retryCount);
        section.setStatus(SectionStatus.SUCCESS);
        reportSectionMapper.insert(section);
        log.info("章节成功 reportId={} section={} model={} retryCount={} latencyMs={}",
                reportId, sectionKey, attempt.modelName(), retryCount, section.getLatencyMs());
        return section;
    }

    private ReportSection saveFailed(
            Long reportId, SectionKey sectionKey, String modelName, int retryCount, long startedAt) {
        ReportSection section = baseSection(reportId, sectionKey, startedAt);
        section.setModelName(modelName);
        section.setRetryCount(retryCount);
        section.setStatus(SectionStatus.FAILED);
        reportSectionMapper.insert(section);
        log.error("章节标记 FAILED reportId={} section={} retryCount={} latencyMs={}",
                reportId, sectionKey, retryCount, section.getLatencyMs());
        return section;
    }

    private ReportSection baseSection(Long reportId, SectionKey sectionKey, long startedAt) {
        ReportSection section = new ReportSection();
        section.setReportId(reportId);
        section.setSectionKey(sectionKey);
        section.setLatencyMs((System.nanoTime() - startedAt) / 1_000_000);
        return section;
    }

    private String snapshotMetrics(Long clientId, LocalDate statMonth) {
        PeriodComparison mom = metricService.monthOverMonth(clientId, statMonth);
        PeriodComparison yoy = metricService.yearOverYear(clientId, statMonth);
        List<Top10Change> top10Changes = metricService.top10Changes(clientId, statMonth);
        KeywordDiff keywordDiff = metricService.keywordChanges(clientId, statMonth);
        List<TrendPoint> trend = metricService.trend(clientId, statMonth, 12);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("monthOverMonth", mom);
        snapshot.put("yearOverYear", yoy);
        snapshot.put("top10Changes", top10Changes);
        snapshot.put("keywordChanges", keywordDiff);
        snapshot.put("trend", trend);
        return jsonMapper.writeValueAsString(snapshot);
    }

    private static ReportStatus summarize(List<ReportSection> sections) {
        long success = sections.stream().filter(section -> section.getStatus() == SectionStatus.SUCCESS).count();
        if (success == sections.size()) {
            return ReportStatus.SUCCESS;
        }
        if (success == 0) {
            return ReportStatus.FAILED;
        }
        return ReportStatus.PARTIAL;
    }

    private ReportResponse toResponse(Report report, List<ReportSection> sections) {
        List<ReportResponse.SectionResponse> sectionResponses = sections.stream()
                .map(section -> new ReportResponse.SectionResponse(
                        section.getSectionKey(),
                        section.getTitle(),
                        section.getContent(),
                        parseHighlights(section.getHighlightsJson()),
                        section.getModelName(),
                        section.getRetryCount(),
                        section.getLatencyMs(),
                        section.getStatus()))
                .toList();
        return new ReportResponse(
                report.getId(),
                report.getClientId(),
                report.getStatMonth(),
                report.getLanguage(),
                report.getStatus(),
                parseMetrics(report.getMetricsJson()),
                report.getCreatedAt(),
                sectionResponses);
    }

    private Object parseMetrics(String metricsJson) {
        if (metricsJson == null || metricsJson.isBlank()) {
            return null;
        }
        return jsonMapper.readValue(metricsJson, Object.class);
    }

    private List<String> parseHighlights(String highlightsJson) {
        if (highlightsJson == null || highlightsJson.isBlank()) {
            return List.of();
        }
        return jsonMapper.readValue(highlightsJson, new TypeReference<List<String>>() {
        });
    }

    static LocalDate parseMonth(String month) {
        if (month == null || month.isBlank()) {
            throw new IllegalArgumentException("month 不能为空");
        }
        if (month.length() == 7) {
            return YearMonth.parse(month).atDay(1);
        }
        return LocalDate.parse(month).withDayOfMonth(1);
    }

    private static String normalizeLanguage(String language) {
        if ("en".equalsIgnoreCase(language) || "zh".equalsIgnoreCase(language)) {
            return language.toLowerCase();
        }
        throw new IllegalArgumentException("language 只支持 zh 或 en");
    }

    private record Attempt(boolean success, SectionDraft draft, String modelName, String error) {
        static Attempt ok(SectionDraft draft, String modelName) {
            return new Attempt(true, draft, modelName, null);
        }

        static Attempt fail(String modelName, String error) {
            return new Attempt(false, null, modelName, error);
        }
    }
}
