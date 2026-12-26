package com.seo.agent.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 整份报告的状态。PARTIAL 表示至少一个章节失败，其余章节仍返回。
 */
public enum ReportStatus {
    PENDING("PENDING"),
    SUCCESS("SUCCESS"),
    PARTIAL("PARTIAL"),
    FAILED("FAILED");

    @EnumValue
    private final String value;

    ReportStatus(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
