package com.seo.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.seo.agent.enums.ReportStatus;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 一份已生成的月报。数字快照放在 {@code metricsJson}，避免事后指标被改写后对不上当时的报告。
 */
@Data
@TableName("report")
public class Report {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long clientId;

    private LocalDate statMonth;

    private String language;

    private ReportStatus status;

    /** 代码算出的环比、趋势点等，JSON 字符串。 */
    private String metricsJson;

    private LocalDateTime createdAt;
}
