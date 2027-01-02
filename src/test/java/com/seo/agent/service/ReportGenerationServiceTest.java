package com.seo.agent.service;

import com.seo.agent.client.ModelReply;
import com.seo.agent.client.ReportModelClient;
import com.seo.agent.dto.ReportResponse;
import com.seo.agent.enums.ReportStatus;
import com.seo.agent.enums.SectionKey;
import com.seo.agent.enums.SectionStatus;
import com.seo.agent.router.ModelRouter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "seo.report.section-timeout-ms=400",
        // 这个测试改了超时配置，会另起一个 Spring 上下文。H2 内存库名要单独一份，避免和默认上下文抢同一份 data.sql。
        "spring.datasource.url=jdbc:h2:mem:seo-report-gen;DB_CLOSE_DELAY=-1"
})
class ReportGenerationServiceTest {

    private static final String VALID_JSON = """
            {"title":"章节标题","content":"这是一段足够长的章节正文，数字已经由代码算好。","highlights":["要点"]}
            """;

    @Autowired
    private ReportGenerationService reportGenerationService;

    @MockitoBean
    private ModelRouter modelRouter;

    private ReportModelClient primary;
    private ReportModelClient backup;

    @BeforeEach
    void setUp() {
        primary = mock(ReportModelClient.class);
        backup = mock(ReportModelClient.class);
        when(primary.name()).thenReturn("deepseek-flash");
        when(backup.name()).thenReturn("qwen-plus");
        when(modelRouter.resolve("zh")).thenReturn(primary);
        when(modelRouter.resolveBackup("zh")).thenReturn(Optional.of(backup));
    }

    @Test
    void allSectionsSucceedWhenPrimaryReturnsValidJson() {
        when(primary.generate(anyString())).thenReturn(reply(VALID_JSON, "deepseek-flash"));

        ReportResponse response = reportGenerationService.generate(1L, "2026-09", "zh");

        assertThat(response.status()).isEqualTo(ReportStatus.SUCCESS);
        assertThat(response.metrics()).isInstanceOf(Map.class);
        assertThat(response.metrics().toString()).contains("7000");
        assertThat(response.sections()).hasSize(4);
        assertThat(response.sections()).allMatch(section -> section.status() == SectionStatus.SUCCESS);
        assertThat(response.sections()).allMatch(section -> "deepseek-flash".equals(section.modelName()));
        assertThat(response.sections()).allMatch(section -> section.retryCount() == 0);
        assertThat(response.sections()).allMatch(section -> section.highlights().equals(List.of("要点")));

        ReportResponse loaded = reportGenerationService.get(response.id());
        assertThat(loaded.status()).isEqualTo(ReportStatus.SUCCESS);
        assertThat(loaded.sections()).hasSize(4);
    }

    @Test
    void retriesOnceWhenPrimaryReturnsInvalidJsonThenSucceeds() {
        ConcurrentHashMap<String, AtomicInteger> attempts = new ConcurrentHashMap<>();
        when(primary.generate(anyString())).thenAnswer(invocation -> {
            String prompt = invocation.getArgument(0);
            int attempt = attempts.computeIfAbsent(sectionOf(prompt), key -> new AtomicInteger()).incrementAndGet();
            if (attempt == 1) {
                return reply("not-json", "deepseek-flash");
            }
            return reply(VALID_JSON, "deepseek-flash");
        });

        ReportResponse response = reportGenerationService.generate(1L, "2026-09", "zh");

        assertThat(response.status()).isEqualTo(ReportStatus.SUCCESS);
        assertThat(response.sections()).allMatch(section -> section.retryCount() == 1);
        assertThat(response.sections()).allMatch(section -> "deepseek-flash".equals(section.modelName()));
    }

    @Test
    void fallsBackToBackupModelAfterPrimaryKeepsFailing() {
        when(primary.generate(anyString())).thenReturn(reply("not-json", "deepseek-flash"));
        when(backup.generate(anyString())).thenReturn(reply(VALID_JSON, "qwen-plus"));

        ReportResponse response = reportGenerationService.generate(1L, "2026-09", "zh");

        assertThat(response.status()).isEqualTo(ReportStatus.SUCCESS);
        assertThat(response.sections()).allMatch(section -> section.status() == SectionStatus.SUCCESS);
        assertThat(response.sections()).allMatch(section -> "qwen-plus".equals(section.modelName()));
        assertThat(response.sections()).allMatch(section -> section.retryCount() == 2);
    }

    @Test
    void oneSectionFailureMarksReportPartial() {
        when(primary.generate(anyString())).thenAnswer(invocation -> {
            String prompt = invocation.getArgument(0);
            if (sectionOf(prompt).equals(SectionKey.TRAFFIC.name())) {
                return reply("not-json", "deepseek-flash");
            }
            return reply(VALID_JSON, "deepseek-flash");
        });
        when(backup.generate(anyString())).thenReturn(reply("still-bad", "qwen-plus"));

        ReportResponse response = reportGenerationService.generate(1L, "2026-09", "zh");

        assertThat(response.status()).isEqualTo(ReportStatus.PARTIAL);
        assertThat(section(response, SectionKey.TRAFFIC).status()).isEqualTo(SectionStatus.FAILED);
        assertThat(response.sections().stream()
                .filter(item -> item.sectionKey() != SectionKey.TRAFFIC))
                .allMatch(item -> item.status() == SectionStatus.SUCCESS);
    }

    @Test
    void allSectionsFailedMarksReportFailed() {
        when(primary.generate(anyString())).thenReturn(reply("not-json", "deepseek-flash"));
        when(backup.generate(anyString())).thenReturn(reply("still-bad", "qwen-plus"));

        ReportResponse response = reportGenerationService.generate(1L, "2026-09", "zh");

        assertThat(response.status()).isEqualTo(ReportStatus.FAILED);
        assertThat(response.sections()).allMatch(section -> section.status() == SectionStatus.FAILED);
    }

    @Test
    void timeoutIsTreatedAsFailureAndFallsBack() {
        when(primary.generate(anyString())).thenAnswer(invocation -> {
            Thread.sleep(1500);
            return reply(VALID_JSON, "deepseek-flash");
        });
        when(backup.generate(anyString())).thenReturn(reply(VALID_JSON, "qwen-plus"));

        ReportResponse response = reportGenerationService.generate(1L, "2026-09", "zh");

        assertThat(response.status()).isEqualTo(ReportStatus.SUCCESS);
        assertThat(response.sections()).allMatch(section -> "qwen-plus".equals(section.modelName()));
        assertThat(response.sections()).allMatch(section -> section.retryCount() == 2);
    }

    private static ReportResponse.SectionResponse section(ReportResponse response, SectionKey key) {
        return response.sections().stream()
                .filter(item -> item.sectionKey() == key)
                .findFirst()
                .orElseThrow();
    }

    private static ModelReply reply(String content, String model) {
        return new ModelReply(content, model, 1, 1, 1L);
    }

    private static String sectionOf(String prompt) {
        if (prompt.contains("「总体概览」")) {
            return SectionKey.OVERVIEW.name();
        }
        if (prompt.contains("「关键词表现」")) {
            return SectionKey.KEYWORDS.name();
        }
        if (prompt.contains("「流量分析」")) {
            return SectionKey.TRAFFIC.name();
        }
        return SectionKey.NEXT_STEPS.name();
    }
}
