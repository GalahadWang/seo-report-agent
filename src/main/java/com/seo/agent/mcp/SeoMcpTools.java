package com.seo.agent.mcp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.seo.agent.dto.BacklinkDiff;
import com.seo.agent.dto.ClientSummary;
import com.seo.agent.dto.KeywordDiff;
import com.seo.agent.dto.PageTrafficChanges;
import com.seo.agent.dto.PeriodComparison;
import com.seo.agent.dto.ReportResponse;
import com.seo.agent.dto.Top10Change;
import com.seo.agent.dto.TrendPoint;
import com.seo.agent.entity.Client;
import com.seo.agent.mapper.ClientMapper;
import com.seo.agent.service.MetricService;
import com.seo.agent.service.ReportGenerationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 把现有指标查询和月报生成暴露成 MCP 工具。
 * 校验失败时返回错误信息，不向外抛异常。
 */
@Service
public class SeoMcpTools {

    private static final Logger log = LoggerFactory.getLogger(SeoMcpTools.class);
    private static final String NUMBER_NOTE = "数字由系统计算，直接引用，不要自己计算。";

    private final ClientMapper clientMapper;
    private final MetricService metricService;
    private final ReportGenerationService reportGenerationService;

    public SeoMcpTools(
            ClientMapper clientMapper,
            MetricService metricService,
            ReportGenerationService reportGenerationService) {
        this.clientMapper = clientMapper;
        this.metricService = metricService;
        this.reportGenerationService = reportGenerationService;
    }

    @Tool(name = "list_clients", description = "列出全部客户，返回每个客户的 ID、名称和报告语言。查指标前先用这个确认客户 ID。" + NUMBER_NOTE)
    public Object listClients() {
        return invoke("list_clients", Map.of(), () -> clientMapper.selectList(
                        new LambdaQueryWrapper<Client>().orderByAsc(Client::getId))
                .stream()
                .map(client -> new ClientSummary(client.getId(), client.getName(), client.getReportLanguage()))
                .toList());
    }

    @Tool(name = "get_month_over_month", description = "查询指定客户某月相对上个月的环比。参数 clientId 是客户 ID，month 格式 yyyy-MM。返回流量、关键词数、前 10 词数、外链数、引用域的当月值、对比值和变化率。" + NUMBER_NOTE)
    public Object getMonthOverMonth(
            @ToolParam(description = "客户 ID") Long clientId,
            @ToolParam(description = "月份，格式 yyyy-MM") String month) {
        return invoke("get_month_over_month", params(clientId, month), () -> {
            ValidatedQuery query = validateClientAndMonth(clientId, month);
            if (query.error() != null) {
                return query.error();
            }
            PeriodComparison comparison = metricService.monthOverMonth(clientId, query.statMonth());
            return comparison;
        });
    }

    @Tool(name = "get_year_over_year", description = "查询指定客户某月相对去年同月的同比。参数 clientId 是客户 ID，month 格式 yyyy-MM。返回流量、关键词数、前 10 词数、外链数、引用域的当月值、对比值和变化率。" + NUMBER_NOTE)
    public Object getYearOverYear(
            @ToolParam(description = "客户 ID") Long clientId,
            @ToolParam(description = "月份，格式 yyyy-MM") String month) {
        return invoke("get_year_over_year", params(clientId, month), () -> {
            ValidatedQuery query = validateClientAndMonth(clientId, month);
            if (query.error() != null) {
                return query.error();
            }
            return metricService.yearOverYear(clientId, query.statMonth());
        });
    }

    @Tool(name = "get_top10_changes", description = "查询指定客户某月前 10 关键词的进入、掉出和排名升降。参数 clientId 是客户 ID，month 格式 yyyy-MM。返回关键词、上月排名、本月排名、页面和变化类型。" + NUMBER_NOTE)
    public Object getTop10Changes(
            @ToolParam(description = "客户 ID") Long clientId,
            @ToolParam(description = "月份，格式 yyyy-MM") String month) {
        return invoke("get_top10_changes", params(clientId, month), () -> {
            ValidatedQuery query = validateClientAndMonth(clientId, month);
            if (query.error() != null) {
                return query.error();
            }
            List<Top10Change> changes = metricService.top10Changes(clientId, query.statMonth());
            return changes;
        });
    }

    @Tool(name = "get_keyword_changes", description = "查询指定客户某月新增和丢失的追踪关键词。参数 clientId 是客户 ID，month 格式 yyyy-MM。返回 gained 和 lost 两个列表，含关键词、排名、页面和搜索量。" + NUMBER_NOTE)
    public Object getKeywordChanges(
            @ToolParam(description = "客户 ID") Long clientId,
            @ToolParam(description = "月份，格式 yyyy-MM") String month) {
        return invoke("get_keyword_changes", params(clientId, month), () -> {
            ValidatedQuery query = validateClientAndMonth(clientId, month);
            if (query.error() != null) {
                return query.error();
            }
            KeywordDiff diff = metricService.keywordChanges(clientId, query.statMonth());
            return diff;
        });
    }

    @Tool(name = "get_traffic_trend", description = "查询指定客户截止到某月的最近若干个月趋势。参数 clientId 是客户 ID，month 格式 yyyy-MM，months 是月数，省略时为 12。返回每个月的流量、关键词数、前 10 词数、外链数和引用域。缺月会跳过，不补 0。" + NUMBER_NOTE)
    public Object getTrafficTrend(
            @ToolParam(description = "客户 ID") Long clientId,
            @ToolParam(description = "截止月份，格式 yyyy-MM") String month,
            @ToolParam(description = "最近几个月，省略时为 12", required = false) Integer months) {
        Map<String, Object> loggedParams = params(clientId, month);
        loggedParams.put("months", months);
        return invoke("get_traffic_trend", loggedParams, () -> {
            ValidatedQuery query = validateClientAndMonth(clientId, month);
            if (query.error() != null) {
                return query.error();
            }
            int monthCount = months == null ? 12 : months;
            if (monthCount <= 0) {
                return error("months 必须大于 0");
            }
            List<TrendPoint> trend = metricService.trend(clientId, query.statMonth(), monthCount);
            return trend;
        });
    }

    @Tool(name = "get_page_traffic_changes", description = "对比指定客户某月和上个月每个 URL 的流量，返回 pages 列表（变化值和变化率，按跌幅从大到小排序），以及 totalPageChange、siteTrafficChange、coverageRate。coverageRate = totalPageChange / siteTrafficChange，保留 4 位小数；siteTrafficChange 为 0 时是 null。参数 clientId 是客户 ID，month 格式 yyyy-MM。没有页面流量数据时 pages 为空列表。" + NUMBER_NOTE)
    public Object getPageTrafficChanges(
            @ToolParam(description = "客户 ID") Long clientId,
            @ToolParam(description = "月份，格式 yyyy-MM") String month) {
        return invoke("get_page_traffic_changes", params(clientId, month), () -> {
            ValidatedQuery query = validateClientAndMonth(clientId, month);
            if (query.error() != null) {
                return query.error();
            }
            PageTrafficChanges changes = metricService.pageTrafficChanges(clientId, query.statMonth());
            return changes;
        });
    }

    @Tool(name = "get_backlink_changes", description = "查询指定客户某月新增和丢失的外链，返回来源域名、权重和目标 URL。参数 clientId 是客户 ID，month 格式 yyyy-MM。没有外链事件时 gained 和 lost 都是空列表。" + NUMBER_NOTE)
    public Object getBacklinkChanges(
            @ToolParam(description = "客户 ID") Long clientId,
            @ToolParam(description = "月份，格式 yyyy-MM") String month) {
        return invoke("get_backlink_changes", params(clientId, month), () -> {
            ValidatedQuery query = validateClientAndMonth(clientId, month);
            if (query.error() != null) {
                return query.error();
            }
            BacklinkDiff diff = metricService.backlinkChanges(clientId, query.statMonth());
            return diff;
        });
    }

    @Tool(name = "generate_monthly_report", description = "为指定客户生成一份月报并写入数据库。参数 clientId 是客户 ID，month 格式 yyyy-MM，language 为 zh 或 en，省略时用客户默认报告语言。返回报告 ID、状态、指标对象和四个章节。这是唯一会写库的工具。" + NUMBER_NOTE)
    public Object generateMonthlyReport(
            @ToolParam(description = "客户 ID") Long clientId,
            @ToolParam(description = "月份，格式 yyyy-MM") String month,
            @ToolParam(description = "报告语言，zh 或 en，省略时用客户默认语言", required = false) String language) {
        Map<String, Object> loggedParams = params(clientId, month);
        loggedParams.put("language", language);
        return invoke("generate_monthly_report", loggedParams, () -> {
            ValidatedQuery query = validateClientAndMonth(clientId, month);
            if (query.error() != null) {
                return query.error();
            }
            String lang = language;
            if (lang == null || lang.isBlank()) {
                lang = query.client().getReportLanguage();
            }
            if (!"zh".equalsIgnoreCase(lang) && !"en".equalsIgnoreCase(lang)) {
                return error("language 只支持 zh 或 en");
            }
            ReportResponse report = reportGenerationService.generate(clientId, month, lang);
            return report;
        });
    }

    private Object invoke(String toolName, Map<String, Object> params, Supplier<Object> action) {
        long startedAt = System.nanoTime();
        try {
            return action.get();
        } catch (RuntimeException ex) {
            log.warn("MCP 工具执行失败 tool={} params={} error={}", toolName, params, ex.toString());
            String message = ex.getMessage() == null || ex.getMessage().isBlank()
                    ? "工具调用失败"
                    : ex.getMessage();
            return error(message);
        } finally {
            long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
            log.info("MCP 工具调用 tool={} params={} durationMs={}", toolName, params, durationMs);
        }
    }

    private ValidatedQuery validateClientAndMonth(Long clientId, String month) {
        if (clientId == null) {
            return ValidatedQuery.fail(error("客户 ID 不能为空"));
        }
        Client client = clientMapper.selectById(clientId);
        if (client == null) {
            return ValidatedQuery.fail(error("客户不存在: " + clientId));
        }
        if (month == null || month.isBlank()) {
            return ValidatedQuery.fail(error("月份不能为空，格式应为 yyyy-MM"));
        }
        if (!month.matches("\\d{4}-\\d{2}")) {
            return ValidatedQuery.fail(error("月份格式错误，应为 yyyy-MM，实际是: " + month));
        }
        try {
            LocalDate statMonth = YearMonth.parse(month).atDay(1);
            return ValidatedQuery.ok(client, statMonth);
        } catch (DateTimeParseException ex) {
            return ValidatedQuery.fail(error("月份格式错误，应为 yyyy-MM，实际是: " + month));
        }
    }

    private static Map<String, Object> params(Long clientId, String month) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("clientId", clientId);
        params.put("month", month);
        return params;
    }

    private static Map<String, String> error(String message) {
        return Map.of("error", message);
    }

    private record ValidatedQuery(Client client, LocalDate statMonth, Map<String, String> error) {
        static ValidatedQuery ok(Client client, LocalDate statMonth) {
            return new ValidatedQuery(client, statMonth, null);
        }

        static ValidatedQuery fail(Map<String, String> error) {
            return new ValidatedQuery(null, null, error);
        }
    }
}
