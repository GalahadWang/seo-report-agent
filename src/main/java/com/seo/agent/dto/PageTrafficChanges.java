package com.seo.agent.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 某月相对上个月的页面流量变化，以及这些页面变化对全站流量变化的覆盖情况。
 * coverageRate = totalPageChange / siteTrafficChange，保留 4 位小数。
 * siteTrafficChange 为 0 时 coverageRate 是 null。
 */
@Data
public class PageTrafficChanges {

    private List<PageTrafficChange> pages = new ArrayList<>();

    /** 所有页面 change 的合计。 */
    private Integer totalPageChange;

    /** 总流量当月值减对比值。 */
    private Integer siteTrafficChange;

    /**
     * totalPageChange / siteTrafficChange，保留 4 位小数。
     * 1.0000 表示页面变化正好覆盖全站流量变化。
     */
    private BigDecimal coverageRate;
}
