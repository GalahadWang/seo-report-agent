package com.seo.agent;

import com.seo.agent.config.SeoProperties;
import com.seo.agent.entity.Report;
import com.seo.agent.entity.ReportSection;
import com.seo.agent.enums.ReportStatus;
import com.seo.agent.enums.SectionKey;
import com.seo.agent.enums.SectionStatus;
import com.seo.agent.mapper.ReportMapper;
import com.seo.agent.mapper.ReportSectionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class Stage1SchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ReportMapper reportMapper;

    @Autowired
    private ReportSectionMapper reportSectionMapper;

    @Autowired
    private SeoProperties seoProperties;

    @Test
    void reportTablesExistAndKeepComputedMetricsSeparateFromSectionText() {
        Integer reportTables = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME IN ('REPORT', 'REPORT_SECTION')",
                Integer.class);
        assertThat(reportTables).isEqualTo(2);

        Report report = new Report();
        report.setClientId(1L);
        report.setStatMonth(LocalDate.of(2026, 9, 1));
        report.setLanguage("zh");
        report.setStatus(ReportStatus.PENDING);
        report.setMetricsJson("{\"organicTraffic\":7000}");
        report.setCreatedAt(LocalDateTime.of(2026, 9, 30, 12, 0));
        reportMapper.insert(report);

        ReportSection section = new ReportSection();
        section.setReportId(report.getId());
        section.setSectionKey(SectionKey.OVERVIEW);
        section.setTitle("总体概览");
        section.setContent("流量下降。");
        section.setHighlightsJson("[\"流量 -30%\"]");
        section.setModelName("deepseek-flash");
        section.setRetryCount(0);
        section.setLatencyMs(1200L);
        section.setStatus(SectionStatus.SUCCESS);
        reportSectionMapper.insert(section);

        Report saved = reportMapper.selectById(report.getId());
        assertThat(saved.getMetricsJson()).contains("7000");

        List<ReportSection> sections = reportSectionMapper.findByReportId(report.getId());
        assertThat(sections).hasSize(1);
        assertThat(sections.get(0).getSectionKey()).isEqualTo(SectionKey.OVERVIEW);
        assertThat(sections.get(0).getModelName()).isEqualTo("deepseek-flash");
    }

    @Test
    void modelSlotsAndMockSwitchAreBoundFromConfig() {
        assertThat(seoProperties.getReport().isMockEnabled()).isFalse();
        assertThat(seoProperties.getLlm().getDeepseek().getModel()).isEqualTo("deepseek-flash");
        assertThat(seoProperties.getLlm().getClaude().configured()).isFalse();
        assertThat(seoProperties.getLlm().getBackup().getBaseUrl())
                .isEqualTo("https://dashscope.aliyuncs.com/compatible-mode/v1");
        assertThat(seoProperties.getLlm().getBackup().getModel()).isEqualTo("qwen-plus");
    }
}
