package com.seo.agent.service.impl;

import com.seo.agent.dto.BacklinkChange;
import com.seo.agent.dto.BacklinkDiff;
import com.seo.agent.dto.KeywordDiff;
import com.seo.agent.dto.MetricDelta;
import com.seo.agent.dto.PageTrafficChange;
import com.seo.agent.dto.PageTrafficChanges;
import com.seo.agent.dto.PeriodComparison;
import com.seo.agent.dto.Top10Change;
import com.seo.agent.dto.TrackedKeyword;
import com.seo.agent.dto.TrendPoint;
import com.seo.agent.entity.BacklinkEvent;
import com.seo.agent.entity.KeywordRank;
import com.seo.agent.entity.MonthlyMetric;
import com.seo.agent.entity.PageTraffic;
import com.seo.agent.enums.EventType;
import com.seo.agent.enums.RankMove;
import com.seo.agent.mapper.BacklinkEventMapper;
import com.seo.agent.mapper.KeywordRankMapper;
import com.seo.agent.mapper.MonthlyMetricMapper;
import com.seo.agent.mapper.PageTrafficMapper;
import com.seo.agent.service.MetricService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class MetricServiceImpl implements MetricService {

    private static final int TOP_N = 10;

    private final MonthlyMetricMapper monthlyMetricMapper;
    private final KeywordRankMapper keywordRankMapper;
    private final PageTrafficMapper pageTrafficMapper;
    private final BacklinkEventMapper backlinkEventMapper;

    public MetricServiceImpl(
            MonthlyMetricMapper monthlyMetricMapper,
            KeywordRankMapper keywordRankMapper,
            PageTrafficMapper pageTrafficMapper,
            BacklinkEventMapper backlinkEventMapper) {
        this.monthlyMetricMapper = monthlyMetricMapper;
        this.keywordRankMapper = keywordRankMapper;
        this.pageTrafficMapper = pageTrafficMapper;
        this.backlinkEventMapper = backlinkEventMapper;
    }

    @Override
    public PeriodComparison monthOverMonth(Long clientId, LocalDate statMonth) {
        LocalDate month = firstOfMonth(statMonth);
        return compare(clientId, month, month.minusMonths(1));
    }

    @Override
    public PeriodComparison yearOverYear(Long clientId, LocalDate statMonth) {
        LocalDate month = firstOfMonth(statMonth);
        return compare(clientId, month, month.minusYears(1));
    }

    @Override
    public List<Top10Change> top10Changes(Long clientId, LocalDate statMonth) {
        LocalDate month = firstOfMonth(statMonth);
        Map<String, KeywordRank> current = byKeyword(clientId, month);
        Map<String, KeywordRank> previous = byKeyword(clientId, month.minusMonths(1));

        List<Top10Change> changes = new ArrayList<>();
        for (String keyword : union(current, previous)) {
            KeywordRank currentRow = current.get(keyword);
            KeywordRank previousRow = previous.get(keyword);
            Integer currentPosition = positionOf(currentRow);
            Integer previousPosition = positionOf(previousRow);
            RankMove move = move(previousPosition, currentPosition);
            if (move == null) {
                continue;
            }
            Top10Change change = new Top10Change();
            change.setKeyword(keyword);
            change.setPreviousPosition(previousPosition);
            change.setCurrentPosition(currentPosition);
            change.setPreviousUrl(previousRow == null ? null : previousRow.getUrl());
            change.setCurrentUrl(currentRow == null ? null : currentRow.getUrl());
            change.setSearchVolume(searchVolume(currentRow, previousRow));
            change.setMove(move);
            changes.add(change);
        }
        changes.sort(Comparator
                .comparing(Top10Change::getPreviousPosition, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Top10Change::getKeyword));
        return changes;
    }

    @Override
    public KeywordDiff keywordChanges(Long clientId, LocalDate statMonth) {
        LocalDate month = firstOfMonth(statMonth);
        Map<String, KeywordRank> current = byKeyword(clientId, month);
        Map<String, KeywordRank> previous = byKeyword(clientId, month.minusMonths(1));

        KeywordDiff diff = new KeywordDiff();
        for (String keyword : union(current, previous)) {
            KeywordRank currentRow = current.get(keyword);
            KeywordRank previousRow = previous.get(keyword);
            Integer currentPosition = positionOf(currentRow);
            Integer previousPosition = positionOf(previousRow);
            if (currentPosition != null && previousPosition == null) {
                diff.getGained().add(toTracked(currentRow));
            } else if (previousPosition != null && currentPosition == null) {
                diff.getLost().add(toTracked(previousRow));
            }
        }
        Comparator<TrackedKeyword> byKeyword = Comparator.comparing(TrackedKeyword::getKeyword);
        diff.getGained().sort(byKeyword);
        diff.getLost().sort(byKeyword);
        return diff;
    }

    @Override
    public List<TrendPoint> trend(Long clientId, LocalDate statMonth, int months) {
        if (months <= 0) {
            throw new IllegalArgumentException("months 必须大于 0");
        }
        LocalDate month = firstOfMonth(statMonth);
        LocalDate fromMonth = month.minusMonths(months - 1L);
        List<TrendPoint> points = new ArrayList<>();
        for (MonthlyMetric row : monthlyMetricMapper.findByClientAndMonthRange(clientId, fromMonth, month)) {
            TrendPoint point = new TrendPoint();
            point.setMonth(row.getStatMonth());
            point.setOrganicTraffic(row.getOrganicTraffic());
            point.setOrganicKeywords(row.getOrganicKeywords());
            point.setTop10Keywords(row.getTop10Keywords());
            point.setBacklinks(row.getBacklinks());
            point.setReferringDomains(row.getReferringDomains());
            points.add(point);
        }
        return points;
    }

    @Override
    public PageTrafficChanges pageTrafficChanges(Long clientId, LocalDate statMonth) {
        LocalDate month = firstOfMonth(statMonth);
        Map<String, Integer> current = byUrl(clientId, month);
        Map<String, Integer> previous = byUrl(clientId, month.minusMonths(1));

        List<PageTrafficChange> pages = new ArrayList<>();
        int totalPageChange = 0;
        if (!current.isEmpty() || !previous.isEmpty()) {
            for (String url : unionUrls(current, previous)) {
                Integer currentTraffic = current.getOrDefault(url, 0);
                Integer previousTraffic = previous.getOrDefault(url, 0);
                PageTrafficChange change = new PageTrafficChange();
                change.setUrl(url);
                change.setCurrent(currentTraffic);
                change.setBaseline(previousTraffic);
                change.setChange(currentTraffic - previousTraffic);
                if (previousTraffic != 0) {
                    change.setChangeRate(BigDecimal.valueOf(currentTraffic - previousTraffic)
                            .divide(BigDecimal.valueOf(previousTraffic), 4, RoundingMode.HALF_UP));
                }
                pages.add(change);
                totalPageChange += change.getChange();
            }
            pages.sort(Comparator
                    .comparing(PageTrafficChange::getChange)
                    .thenComparing(PageTrafficChange::getUrl));
        }

        MonthlyMetric currentMetric = requiredMetric(clientId, month);
        MonthlyMetric baselineMetric = requiredMetric(clientId, month.minusMonths(1));
        int siteTrafficChange = currentMetric.getOrganicTraffic() - baselineMetric.getOrganicTraffic();

        PageTrafficChanges result = new PageTrafficChanges();
        result.setPages(pages);
        result.setTotalPageChange(totalPageChange);
        result.setSiteTrafficChange(siteTrafficChange);
        if (siteTrafficChange != 0) {
            result.setCoverageRate(BigDecimal.valueOf(totalPageChange)
                    .divide(BigDecimal.valueOf(siteTrafficChange), 4, RoundingMode.HALF_UP));
        }
        return result;
    }

    @Override
    public BacklinkDiff backlinkChanges(Long clientId, LocalDate statMonth) {
        LocalDate month = firstOfMonth(statMonth);
        BacklinkDiff diff = new BacklinkDiff();
        for (BacklinkEvent event : backlinkEventMapper.findByClientAndMonth(clientId, month)) {
            BacklinkChange change = toBacklinkChange(event);
            if (event.getEventType() == EventType.NEW) {
                diff.getGained().add(change);
            } else if (event.getEventType() == EventType.LOST) {
                diff.getLost().add(change);
            }
        }
        return diff;
    }

    private PeriodComparison compare(Long clientId, LocalDate month, LocalDate baselineMonth) {
        MonthlyMetric current = requiredMetric(clientId, month);
        MonthlyMetric baseline = requiredMetric(clientId, baselineMonth);

        PeriodComparison comparison = new PeriodComparison();
        comparison.setClientId(clientId);
        comparison.setStatMonth(month);
        comparison.setBaselineMonth(baselineMonth);
        comparison.setOrganicTraffic(delta(current.getOrganicTraffic(), baseline.getOrganicTraffic()));
        comparison.setOrganicKeywords(delta(current.getOrganicKeywords(), baseline.getOrganicKeywords()));
        comparison.setTop10Keywords(delta(current.getTop10Keywords(), baseline.getTop10Keywords()));
        comparison.setBacklinks(delta(current.getBacklinks(), baseline.getBacklinks()));
        comparison.setReferringDomains(delta(current.getReferringDomains(), baseline.getReferringDomains()));
        return comparison;
    }

    private MonthlyMetric requiredMetric(Long clientId, LocalDate statMonth) {
        MonthlyMetric metric = monthlyMetricMapper.findByClientAndMonth(clientId, statMonth);
        if (metric == null) {
            throw new IllegalArgumentException("客户 " + clientId + " 没有 " + statMonth + " 的月度指标");
        }
        return metric;
    }

    private Map<String, KeywordRank> byKeyword(Long clientId, LocalDate statMonth) {
        Map<String, KeywordRank> rows = new HashMap<>();
        for (KeywordRank row : keywordRankMapper.findByClientAndMonth(clientId, statMonth)) {
            rows.put(row.getKeyword(), row);
        }
        return rows;
    }

    private Map<String, Integer> byUrl(Long clientId, LocalDate statMonth) {
        Map<String, Integer> rows = new HashMap<>();
        for (PageTraffic row : pageTrafficMapper.findByClientAndMonth(clientId, statMonth)) {
            rows.put(row.getUrl(), row.getTraffic());
        }
        return rows;
    }

    private static List<String> unionUrls(Map<String, Integer> current, Map<String, Integer> previous) {
        List<String> urls = new ArrayList<>(current.keySet());
        for (String url : previous.keySet()) {
            if (!current.containsKey(url)) {
                urls.add(url);
            }
        }
        return urls;
    }

    private static BacklinkChange toBacklinkChange(BacklinkEvent event) {
        BacklinkChange change = new BacklinkChange();
        change.setSourceDomain(event.getSourceDomain());
        change.setAuthorityScore(event.getAuthorityScore());
        change.setTargetUrl(event.getTargetUrl());
        change.setEventType(event.getEventType());
        return change;
    }

    private static MetricDelta delta(Integer current, Integer baseline) {
        MetricDelta delta = new MetricDelta();
        delta.setCurrent(current);
        delta.setBaseline(baseline);
        if (current == null || baseline == null || baseline == 0) {
            return delta;
        }
        delta.setChangeRate(BigDecimal.valueOf(current - baseline)
                .divide(BigDecimal.valueOf(baseline), 4, RoundingMode.HALF_UP));
        return delta;
    }

    private static RankMove move(Integer previous, Integer current) {
        boolean previousTop = previous != null && previous <= TOP_N;
        boolean currentTop = current != null && current <= TOP_N;
        if (previousTop && !currentTop) {
            return RankMove.DROPPED;
        }
        if (!previousTop && currentTop) {
            return RankMove.ENTERED;
        }
        if (!previousTop) {
            return null;
        }
        int compared = Integer.compare(current, previous);
        if (compared < 0) {
            return RankMove.UP;
        }
        if (compared > 0) {
            return RankMove.DOWN;
        }
        return RankMove.UNCHANGED;
    }

    private static Integer positionOf(KeywordRank row) {
        return row == null ? null : row.getPosition();
    }

    private static Integer searchVolume(KeywordRank current, KeywordRank previous) {
        if (current != null && current.getSearchVolume() != null) {
            return current.getSearchVolume();
        }
        return previous == null ? null : previous.getSearchVolume();
    }

    private static TrackedKeyword toTracked(KeywordRank row) {
        TrackedKeyword keyword = new TrackedKeyword();
        keyword.setKeyword(row.getKeyword());
        keyword.setPosition(row.getPosition());
        keyword.setUrl(row.getUrl());
        keyword.setSearchVolume(row.getSearchVolume());
        return keyword;
    }

    private static List<String> union(Map<String, KeywordRank> current, Map<String, KeywordRank> previous) {
        List<String> keywords = new ArrayList<>(current.keySet());
        for (String keyword : previous.keySet()) {
            if (!current.containsKey(keyword)) {
                keywords.add(keyword);
            }
        }
        return keywords;
    }

    private static LocalDate firstOfMonth(LocalDate statMonth) {
        if (statMonth == null) {
            throw new IllegalArgumentException("statMonth 不能为空");
        }
        return statMonth.withDayOfMonth(1);
    }
}
