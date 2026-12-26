package com.seo.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seo.agent.entity.KeywordRank;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface KeywordRankMapper extends BaseMapper<KeywordRank> {

    default List<KeywordRank> findByClientAndMonth(Long clientId, LocalDate statMonth) {
        return selectList(new LambdaQueryWrapper<KeywordRank>()
                .eq(KeywordRank::getClientId, clientId)
                .eq(KeywordRank::getStatMonth, statMonth));
    }
}
