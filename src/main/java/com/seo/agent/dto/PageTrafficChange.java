package com.seo.agent.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 一个 URL 这个月相对上个月的流量变化。
 * change = current - baseline；changeRate = change / baseline，保留 4 位小数。
 */
@Data
public class PageTrafficChange {

    private String url;

    private Integer current;

    private Integer baseline;

    private Integer change;

    /**
     * (current - baseline) / baseline，保留 4 位小数。
     * 上个月没有这行或流量为 0 时是 null。
     */
    private BigDecimal changeRate;
}
