package com.seo.agent.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class PeriodComparison {

    private Long clientId;

    private LocalDate statMonth;

    private LocalDate baselineMonth;

    private MetricDelta organicTraffic;

    private MetricDelta organicKeywords;

    private MetricDelta top10Keywords;

    private MetricDelta backlinks;

    private MetricDelta referringDomains;
}
