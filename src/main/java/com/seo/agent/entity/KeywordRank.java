package com.seo.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;

@Data
@TableName("keyword_rank")
public class KeywordRank {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long clientId;

    private LocalDate statMonth;

    private String keyword;

    private Integer position;

    private Integer searchVolume;

    private String url;
}
