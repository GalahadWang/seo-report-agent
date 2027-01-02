package com.seo.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seo.agent.entity.PageTraffic;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface PageTrafficMapper extends BaseMapper<PageTraffic> {

    default List<PageTraffic> findByClientAndMonth(Long clientId, LocalDate statMonth) {
        return selectList(new LambdaQueryWrapper<PageTraffic>()
                .eq(PageTraffic::getClientId, clientId)
                .eq(PageTraffic::getStatMonth, statMonth));
    }
}
