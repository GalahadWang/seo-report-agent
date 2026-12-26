package com.seo.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.seo.agent.enums.EventType;
import lombok.Data;

import java.time.LocalDate;

@Data
@TableName("backlink_event")
public class BacklinkEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long clientId;

    private LocalDate statMonth;

    private String sourceDomain;

    private EventType eventType;

    private Integer authorityScore;

    private String targetUrl;
}
