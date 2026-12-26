package com.seo.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seo.agent.entity.MonthlyMetric;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;

@Mapper
public interface MonthlyMetricMapper extends BaseMapper<MonthlyMetric> {

    default MonthlyMetric findByClientAndMonth(Long clientId, LocalDate statMonth) {
        return selectOne(new LambdaQueryWrapper<MonthlyMetric>()
                .eq(MonthlyMetric::getClientId, clientId)
                .eq(MonthlyMetric::getStatMonth, statMonth));
    }
}
