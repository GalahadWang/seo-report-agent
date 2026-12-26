package com.seo.agent.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 报告固定四个章节。每章单独组装 prompt，数字由代码算好再传入。
 */
public enum SectionKey {
    OVERVIEW("OVERVIEW"),
    KEYWORDS("KEYWORDS"),
    TRAFFIC("TRAFFIC"),
    NEXT_STEPS("NEXT_STEPS");

    @EnumValue
    private final String value;

    SectionKey(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
