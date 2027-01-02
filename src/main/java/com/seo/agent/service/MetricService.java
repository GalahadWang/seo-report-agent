package com.seo.agent.service;

import com.seo.agent.dto.BacklinkDiff;
import com.seo.agent.dto.KeywordDiff;
import com.seo.agent.dto.PageTrafficChanges;
import com.seo.agent.dto.PeriodComparison;
import com.seo.agent.dto.Top10Change;
import com.seo.agent.dto.TrendPoint;

import java.time.LocalDate;
import java.util.List;

public interface MetricService {

    /** 这个月相对上个月。 */
    PeriodComparison monthOverMonth(Long clientId, LocalDate statMonth);

    /** 这个月相对去年同月。 */
    PeriodComparison yearOverYear(Long clientId, LocalDate statMonth);

    /**
     * 上个月或这个月排进前 10 的词。
     * 掉出前 100 时看 {@code previousUrl}，不要用这个月的 url 判断页面。
     */
    List<Top10Change> top10Changes(Long clientId, LocalDate statMonth);

    /**
     * 新增：这个月有排名，上个月没有这行或 position 为 null。
     * 丢失：上个月有排名，这个月没有这行或 position 为 null。
     */
    KeywordDiff keywordChanges(Long clientId, LocalDate statMonth);

    /**
     * 截止到 {@code statMonth} 的最近若干个月，给趋势图用。
     * 缺月就跳过，不补 0，避免把没数据画成流量归零。
     */
    List<TrendPoint> trend(Long clientId, LocalDate statMonth, int months);

    /**
     * 这个月相对上个月，每个 URL 的流量变化。
     * 按变化值从小到大排，跌得最多的在前面。
     * 同时返回页面 change 合计、全站流量变化，以及覆盖率。
     * 这个月和上个月都没有页面流量时，pages 为空列表。
     */
    PageTrafficChanges pageTrafficChanges(Long clientId, LocalDate statMonth);

    /**
     * 这个月新增和丢失的外链。
     * 这个月没有外链事件时，gained 和 lost 都是空列表。
     */
    BacklinkDiff backlinkChanges(Long clientId, LocalDate statMonth);
}
