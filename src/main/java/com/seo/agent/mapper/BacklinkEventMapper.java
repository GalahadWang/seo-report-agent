package com.seo.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seo.agent.entity.BacklinkEvent;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface BacklinkEventMapper extends BaseMapper<BacklinkEvent> {

    default List<BacklinkEvent> findByClientAndMonth(Long clientId, LocalDate statMonth) {
        return selectList(new LambdaQueryWrapper<BacklinkEvent>()
                .eq(BacklinkEvent::getClientId, clientId)
                .eq(BacklinkEvent::getStatMonth, statMonth)
                .orderByAsc(BacklinkEvent::getSourceDomain)
                .orderByAsc(BacklinkEvent::getTargetUrl));
    }
}