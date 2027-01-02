package com.seo.agent.mcp;

import com.seo.agent.dto.BacklinkDiff;
import com.seo.agent.dto.ClientSummary;
import com.seo.agent.dto.KeywordDiff;
import com.seo.agent.dto.PageTrafficChange;
import com.seo.agent.dto.PageTrafficChanges;
import com.seo.agent.dto.PeriodComparison;
import com.seo.agent.dto.ReportResponse;
import com.seo.agent.dto.Top10Change;
import com.seo.agent.dto.TrendPoint;
import com.seo.agent.enums.ReportStatus;
import com.seo.agent.service.MetricService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:seo-mcp;DB_CLOSE_DELAY=-1",
        "seo.report.mock-enabled=true"
})
class SeoMcpToolsTest {

    private static final LocalDate SEPTEMBER = LocalDate.of(2026, 9, 1);
    private static final Set<String> TOOL_NAMES = Set.of(
            "list_clients",
            "get_month_over_month",
            "get_year_over_year",
            "get_top10_changes",
            "get_keyword_changes",
            "get_traffic_trend",
            "get_page_traffic_changes",
            "get_backlink_changes",
            "generate_monthly_report");

    @Autowired
    private SeoMcpTools seoMcpTools;

    @Autowired
    private MetricService metricService;

    @Autowired
    private List<ToolCallbackProvider> toolCallbackProviders;

    @Test
    void allToolsAreRegistered() {
        Set<String> registered = toolCallbackProviders.stream()
                .flatMap(provider -> Arrays.stream(provider.getToolCallbacks()))
                .map(ToolCallback::getToolDefinition)
                .map(definition -> definition.name())
                .collect(Collectors.toSet());
        assertThat(registered).containsAll(TOOL_NAMES);
    }

    @Test
    @SuppressWarnings("unchecked")
    void client1SeptemberToolsMatchMetricService() {
        List<ClientSummary> clients = (List<ClientSummary>) seoMcpTools.listClients();
        assertThat(clients).extracting(ClientSummary::id).contains(1L);
        assertThat(clients.stream().filter(client -> client.id() == 1L).findFirst())
                .hasValueSatisfying(client -> {
                    assertThat(client.name()).isEqualTo("北栈科技");
                    assertThat(client.reportLanguage()).isEqualTo("zh");
                });

        assertThat(seoMcpTools.getMonthOverMonth(1L, "2026-09"))
                .isEqualTo(metricService.monthOverMonth(1L, SEPTEMBER));
        assertThat(seoMcpTools.getYearOverYear(1L, "2026-09"))
                .isEqualTo(metricService.yearOverYear(1L, SEPTEMBER));
        assertThat(seoMcpTools.getTop10Changes(1L, "2026-09"))
                .isEqualTo(metricService.top10Changes(1L, SEPTEMBER));
        assertThat(seoMcpTools.getKeywordChanges(1L, "2026-09"))
                .isEqualTo(metricService.keywordChanges(1L, SEPTEMBER));
        assertThat(seoMcpTools.getTrafficTrend(1L, "2026-09", 12))
                .isEqualTo(metricService.trend(1L, SEPTEMBER, 12));
        assertThat(seoMcpTools.getPageTrafficChanges(1L, "2026-09"))
                .isEqualTo(metricService.pageTrafficChanges(1L, SEPTEMBER));
        assertThat(seoMcpTools.getBacklinkChanges(1L, "2026-09"))
                .isEqualTo(metricService.backlinkChanges(1L, SEPTEMBER));

        PeriodComparison monthOverMonth = (PeriodComparison) seoMcpTools.getMonthOverMonth(1L, "2026-09");
        assertThat(monthOverMonth.getOrganicTraffic().getCurrent()).isEqualTo(7000);

        PageTrafficChanges pageChanges = (PageTrafficChanges) seoMcpTools.getPageTrafficChanges(1L, "2026-09");
        assertThat(pageChanges.getPages().get(0).getUrl()).startsWith("/blog");
        assertThat(pageChanges.getPages().get(0).getChange()).isNegative();
        assertThat(pageChanges.getTotalPageChange()).isEqualTo(-3000);
        assertThat(pageChanges.getSiteTrafficChange()).isEqualTo(-3000);
        assertThat(pageChanges.getCoverageRate()).isEqualByComparingTo("1.0000");

        ReportResponse report = (ReportResponse) seoMcpTools.generateMonthlyReport(1L, "2026-09", "zh");
        assertThat(report.status()).isEqualTo(ReportStatus.SUCCESS);
        assertThat(report.clientId()).isEqualTo(1L);
        assertThat(report.metrics()).isInstanceOf(Map.class);
        assertThat(report.metrics().toString()).contains("7000");
        assertThat(report.sections()).hasSize(4);
    }

    @Test
    void missingClientAndBadMonthReturnErrorWithoutThrowing() {
        assertThatCode(() -> seoMcpTools.getMonthOverMonth(999L, "2026-09")).doesNotThrowAnyException();
        assertThat(seoMcpTools.getMonthOverMonth(999L, "2026-09").toString()).contains("客户不存在");

        assertThatCode(() -> seoMcpTools.getPageTrafficChanges(1L, "2026/09")).doesNotThrowAnyException();
        assertThat(seoMcpTools.getPageTrafficChanges(1L, "2026/09").toString()).contains("yyyy-MM");

        assertThat(seoMcpTools.getBacklinkChanges(1L, "2026-07")).isEqualTo(metricService.backlinkChanges(1L, LocalDate.of(2026, 7, 1)));
        BacklinkDiff empty = (BacklinkDiff) seoMcpTools.getBacklinkChanges(1L, "2026-07");
        assertThat(empty.getGained()).isEmpty();
        assertThat(empty.getLost()).isEmpty();

        KeywordDiff keywords = (KeywordDiff) seoMcpTools.getKeywordChanges(1L, "2026-09");
        assertThat(keywords.getLost()).extracting("keyword").contains("博客排名因素");

        List<Top10Change> top10 = castList(seoMcpTools.getTop10Changes(1L, "2026-09"));
        assertThat(top10).isNotEmpty();

        List<TrendPoint> trend = castList(seoMcpTools.getTrafficTrend(1L, "2026-09", null));
        assertThat(trend).hasSize(12);
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> castList(Object value) {
        return (List<T>) value;
    }
}
