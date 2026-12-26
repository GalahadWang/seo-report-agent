package com.seo.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("client")
public class Client {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private String domain;

    private String industry;

    private String reportLanguage;
}
