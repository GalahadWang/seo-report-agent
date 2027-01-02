package com.seo.agent.dto;

import com.seo.agent.enums.EventType;
import lombok.Data;

/**
 * 这个月新增或丢失的一条外链。
 */
@Data
public class BacklinkChange {

    private String sourceDomain;

    private Integer authorityScore;

    private String targetUrl;

    private EventType eventType;
}
