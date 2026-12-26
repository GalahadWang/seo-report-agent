package com.seo.agent.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class MetricDelta {

    private Integer current;

    private Integer baseline;

    /**
     * (current - baseline) / baseline，保留 4 位小数。
     * -0.3000 表示下降 30%。基准月缺失或为 0 时是 null。
     */
    private BigDecimal changeRate;
}
