package com.seo.agent.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

public enum EventType {
    NEW("NEW"),
    LOST("LOST");

    @EnumValue
    private final String value;

    EventType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
