package com.seo.agent.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * 趋势图上的一个点。数字直接来自 monthly_metric，不经过模型。
 */
@Data
public class TrendPoint {

    private LocalDate month;

    private Integer organicTraffic;

    private Integer organicKeywords;

    private Integer top10Keywords;

    private Integer backlinks;

    private Integer referringDomains;
}
