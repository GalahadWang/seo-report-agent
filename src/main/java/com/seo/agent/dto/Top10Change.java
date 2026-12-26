package com.seo.agent.dto;

import com.seo.agent.enums.RankMove;
import lombok.Data;

@Data
public class Top10Change {

    private String keyword;

    private Integer previousPosition;

    private Integer currentPosition;

    /** 上个月排名所在页面。掉出前 100 时这个月的 url 会是 null，归属要看这个字段。 */
    private String previousUrl;

    private String currentUrl;

    private Integer searchVolume;

    private RankMove move;
}
