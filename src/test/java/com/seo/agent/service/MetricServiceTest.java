package com.seo.agent.service;

import com.seo.agent.dto.BacklinkDiff;
import com.seo.agent.dto.KeywordDiff;
import com.seo.agent.dto.PageTrafficChange;
import com.seo.agent.dto.PageTrafficChanges;
import com.seo.agent.dto.PeriodComparison;
import com.seo.agent.dto.Top10Change;
import com.seo.agent.enums.EventType;
import com.seo.agent.enums.RankMove;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class MetricServiceTest {

    private static final LocalDate SEPTEMBER = LocalDate.of(2026, 9, 1);

    @Autowired
    private MetricService metricService;

    @Test
    void clientATrafficDropsThirtyPercentAndBlogKeywordsLeaveTop10() {
        PeriodComparison monthOverMonth = metricService.monthOverMonth(1L, SEPTEMBER);
        assertThat(monthOverMonth.getOrganicTraffic().getCurrent()).isEqualTo(7000);
        assertThat(monthOverMonth.getOrganicTraffic().getBaseline()).isEqualTo(10000);
        assertThat(monthOverMonth.getOrganicTraffic().getChangeRate()).isEqualByComparingTo("-0.3000");
        assertThat(monthOverMonth.getTop10Keywords().getChangeRate()).isEqualByComparingTo("-0.1000");

        PeriodComparison yearOverYear = metricService.yearOverYear(1L, SEPTEMBER);
        assertThat(yearOverYear.getBaselineMonth()).isEqualTo(LocalDate.of(2025, 9, 1));
        assertThat(yearOverYear.getOrganicTraffic().getBaseline()).isEqualTo(9600);
        assertThat(yearOverYear.getOrganicTraffic().getChangeRate()).isEqualByComparingTo("-0.2708");

        Map<String, Top10Change> changes = metricService.top10Changes(1L, SEPTEMBER).stream()
                .collect(Collectors.toMap(Top10Change::getKeyword, Function.identity()));
        assertDropped(changes.get("企业博客写作"), "/blog/guide-a", 3, 18);
        assertDropped(changes.get("内容营销方案"), "/blog/guide-b", 7, 22);
        assertDropped(changes.get("博客排名因素"), "/blog/guide-c", 5, null);
        assertThat(changes.get("北栈产品介绍").getMove()).isEqualTo(RankMove.UNCHANGED);
        assertThat(changes.get("北栈官网").getMove()).isEqualTo(RankMove.UP);

        var trend = metricService.trend(1L, SEPTEMBER, 12);
        assertThat(trend).hasSize(12);
        assertThat(trend.get(0).getMonth()).isEqualTo(LocalDate.of(2025, 10, 1));
        assertThat(trend.get(0).getOrganicTraffic()).isEqualTo(9800);
        assertThat(trend.get(11).getMonth()).isEqualTo(SEPTEMBER);
        assertThat(trend.get(11).getOrganicTraffic()).isEqualTo(7000);
    }

    @Test
    void clientBTrafficRisesFortyPercent() {
        PeriodComparison monthOverMonth = metricService.monthOverMonth(2L, SEPTEMBER);
        assertThat(monthOverMonth.getOrganicTraffic().getChangeRate()).isEqualByComparingTo("0.4000");
        assertThat(monthOverMonth.getBacklinks().getCurrent()).isEqualTo(502);
        assertThat(monthOverMonth.getBacklinks().getBaseline()).isEqualTo(500);

        Map<String, Top10Change> changes = metricService.top10Changes(2L, SEPTEMBER).stream()
                .collect(Collectors.toMap(Top10Change::getKeyword, Function.identity()));
        assertThat(changes.get("实木家具保养").getMove()).isEqualTo(RankMove.ENTERED);
        assertThat(changes.get("南湾餐桌").getMove()).isEqualTo(RankMove.UP);
    }

    @Test
    void clientABlogPagesDropInSeptemberAndEmptyMonthsReturnEmptyLists() {
        PageTrafficChanges pageChanges = metricService.pageTrafficChanges(1L, SEPTEMBER);
        List<PageTrafficChange> changes = pageChanges.getPages();
        assertThat(changes).extracting(PageTrafficChange::getUrl)
                .containsExactly("/blog/guide-a", "/blog/guide-b", "/blog/guide-c", "/", "/product");
        assertThat(changes.get(0).getBaseline()).isEqualTo(1500);
        assertThat(changes.get(0).getCurrent()).isEqualTo(400);
        assertThat(changes.get(0).getChange()).isEqualTo(-1100);
        assertThat(changes.get(0).getChangeRate()).isEqualByComparingTo("-0.7333");
        assertThat(changes.get(1).getChange()).isEqualTo(-1050);
        assertThat(changes.get(2).getChange()).isEqualTo(-850);
        assertThat(changes.get(3).getChange()).isEqualTo(0);
        assertThat(changes.get(4).getChange()).isEqualTo(0);
        assertThat(pageChanges.getTotalPageChange()).isEqualTo(-3000);
        assertThat(pageChanges.getSiteTrafficChange()).isEqualTo(-3000);
        assertThat(pageChanges.getCoverageRate()).isEqualByComparingTo("1.0000");

        BacklinkDiff clientABacklinks = metricService.backlinkChanges(1L, SEPTEMBER);
        assertThat(clientABacklinks.getGained()).isEmpty();
        assertThat(clientABacklinks.getLost()).isEmpty();

        PageTrafficChanges emptyPages = metricService.pageTrafficChanges(1L, LocalDate.of(2026, 7, 1));
        assertThat(emptyPages.getPages()).isEmpty();
        assertThat(emptyPages.getTotalPageChange()).isEqualTo(0);
        BacklinkDiff emptyMonth = metricService.backlinkChanges(1L, LocalDate.of(2026, 7, 1));
        assertThat(emptyMonth.getGained()).isEmpty();
        assertThat(emptyMonth.getLost()).isEmpty();
    }

    @Test
    void clientBGainsBacklinksAndClientDLosesOne() {
        BacklinkDiff clientB = metricService.backlinkChanges(2L, SEPTEMBER);
        assertThat(clientB.getGained()).extracting("sourceDomain")
                .containsExactly("authority-news.example", "design-review.example");
        assertThat(clientB.getGained()).extracting("authorityScore").containsExactly(72, 61);
        assertThat(clientB.getGained()).extracting("targetUrl").containsExactly("/product", "/blog/story");
        assertThat(clientB.getGained()).allMatch(change -> change.getEventType() == EventType.NEW);
        assertThat(clientB.getLost()).isEmpty();

        BacklinkDiff clientD = metricService.backlinkChanges(4L, SEPTEMBER);
        assertThat(clientD.getGained()).isEmpty();
        assertThat(clientD.getLost()).extracting("sourceDomain").containsExactly("old-forum.example");
        assertThat(clientD.getLost().get(0).getAuthorityScore()).isEqualTo(12);
        assertThat(clientD.getLost().get(0).getTargetUrl()).isEqualTo("/tents");
        assertThat(clientD.getLost().get(0).getEventType()).isEqualTo(EventType.LOST);
    }

    @Test
    void clientCGainsAndLosesTrackedKeywords() {
        KeywordDiff diff = metricService.keywordChanges(3L, SEPTEMBER);
        assertThat(diff.getGained()).extracting("keyword").containsExactly("语言成绩");
        assertThat(diff.getLost()).extracting("keyword").containsExactly("中介费用");
        assertThat(diff.getLost().get(0).getPosition()).isEqualTo(30);
        assertThat(diff.getLost().get(0).getUrl()).isEqualTo("/");
    }

    private static void assertDropped(Top10Change change, String previousUrl, int previousPosition, Integer currentPosition) {
        assertThat(change).isNotNull();
        assertThat(change.getMove()).isEqualTo(RankMove.DROPPED);
        assertThat(change.getPreviousUrl()).isEqualTo(previousUrl);
        assertThat(change.getPreviousPosition()).isEqualTo(previousPosition);
        assertThat(change.getCurrentPosition()).isEqualTo(currentPosition);
    }
}
