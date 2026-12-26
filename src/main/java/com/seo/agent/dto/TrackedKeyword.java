package com.seo.agent.dto;

import lombok.Data;

@Data
public class TrackedKeyword {

    private String keyword;

    private Integer position;

    private String url;

    private Integer searchVolume;
}
