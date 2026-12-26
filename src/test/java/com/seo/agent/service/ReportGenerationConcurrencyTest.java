package com.seo.agent.service;

import com.seo.agent.client.ModelReply;
import com.seo.agent.client.ReportModelClient;
import com.seo.agent.dto.ReportResponse;
import com.seo.agent.enums.ReportStatus;
import com.seo.agent.enums.SectionStatus;
import com.seo.agent.router.ModelRouter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 用很小的线程池同时生成多份报告。
 * 如果章节任务和模型调用还共用一个池，章节线程会占满全部线程，模型调用排不上，最终全部超时。
 */
@SpringBootTest(properties = {
        "seo.report.section-timeout-ms=400",
        "seo.report.section-core-pool-size=4",
        "seo.report.section-max-pool-size=4",
        "seo.report.section-queue-capacity=16",
        "seo.report.model-call-core-pool-size=4",
        "seo.report.model-call-max-pool-size=4",
        "seo.report.model-call-queue-capacity=16",
        "spring.datasource.url=jdbc:h2:mem:seo-report-pool;DB_CLOSE_DELAY=-1"
})
class ReportGenerationConcurrencyTest {

    private static final String VALID_JSON = """
            {"title":"章节标题","content":"这是一段足够长的章节正文，数字已经由代码算好。","highlights":["要点"]}
            """;

    @Autowired
    private ReportGenerationService reportGenerationService;

    @MockitoBean
    private ModelRouter modelRouter;

    @BeforeEach
    void setUp() {
        ReportModelClient primary = mock(ReportModelClient.class);
        when(primary.name()).thenReturn("deepseek-flash");
        when(primary.generate(anyString())).thenAnswer(invocation -> {
            Thread.sleep(80);
            return new ModelReply(VALID_JSON, "deepseek-flash", 1, 1, 80L);
        });
        when(modelRouter.resolve("zh")).thenReturn(primary);
        when(modelRouter.resolveBackup("zh")).thenReturn(Optional.empty());
    }

    @Test
    void concurrentReportsDoNotAllTimeoutWhenPoolsAreSmall() throws Exception {
        ExecutorService callers = Executors.newFixedThreadPool(3);
        try {
            List<Future<ReportResponse>> futures = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                futures.add(callers.submit(() -> reportGenerationService.generate(1L, "2026-09", "zh")));
            }

            List<ReportResponse> responses = new ArrayList<>();
            for (Future<ReportResponse> future : futures) {
                responses.add(future.get(8, TimeUnit.SECONDS));
            }

            assertThat(responses).hasSize(3);
            assertThat(responses).allMatch(response -> response.status() == ReportStatus.SUCCESS);
            assertThat(responses).allMatch(response -> response.sections().size() == 4);
            assertThat(responses).allMatch(response -> response.sections().stream()
                    .allMatch(section -> section.status() == SectionStatus.SUCCESS
                            && section.retryCount() == 0));
        } finally {
            callers.shutdownNow();
        }
    }
}
