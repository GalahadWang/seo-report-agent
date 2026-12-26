package com.seo.agent.controller;

import com.seo.agent.dto.KeywordDiff;
import com.seo.agent.dto.PeriodComparison;
import com.seo.agent.dto.Top10Change;
import com.seo.agent.dto.TrendPoint;
import com.seo.agent.service.MetricService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
public class MetricController {

    private final MetricService metricService;

    public MetricController(MetricService metricService) {
        this.metricService = metricService;
    }

    @GetMapping("/metrics")
    public MetricResponse metrics(@RequestParam Long clientId, @RequestParam LocalDate month) {
        return new MetricResponse(
                metricService.monthOverMonth(clientId, month),
                metricService.yearOverYear(clientId, month),
                metricService.top10Changes(clientId, month),
                metricService.keywordChanges(clientId, month),
                metricService.trend(clientId, month, 12));
    }

    public record MetricResponse(
            PeriodComparison monthOverMonth,
            PeriodComparison yearOverYear,
            List<Top10Change> top10Changes,
            KeywordDiff keywordChanges,
            List<TrendPoint> trend) {
    }
}
