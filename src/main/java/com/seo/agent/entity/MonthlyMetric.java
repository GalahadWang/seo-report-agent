package com.seo.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;

@Data
@TableName("monthly_metric")
public class MonthlyMetric {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long clientId;

    private LocalDate statMonth;

    private Integer organicTraffic;

    private Integer organicKeywords;

    private Integer top10Keywords;

    private Integer backlinks;

    private Integer referringDomains;
}
