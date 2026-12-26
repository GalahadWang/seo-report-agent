package com.seo.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.seo.agent.enums.SectionKey;
import com.seo.agent.enums.SectionStatus;
import lombok.Data;

/**
 * 报告中的一个章节。这里记下实际应答的模型、重试次数和耗时，方便事后核对降级有没有发生。
 */
@Data
@TableName("report_section")
public class ReportSection {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long reportId;

    private SectionKey sectionKey;

    private String title;

    private String content;

    /** 模型返回的 highlights 数组，存 JSON 字符串。 */
    private String highlightsJson;

    private String modelName;

    private Integer retryCount;

    private Long latencyMs;

    private SectionStatus status;
}
