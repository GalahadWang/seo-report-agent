package com.seo.agent.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 单个章节的状态。失败只标记这一章，不把整份报告直接丢掉。
 */
public enum SectionStatus {
    PENDING("PENDING"),
    SUCCESS("SUCCESS"),
    FAILED("FAILED");

    @EnumValue
    private final String value;

    SectionStatus(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
