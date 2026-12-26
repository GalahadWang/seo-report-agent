package com.seo.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seo.agent.entity.ReportSection;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ReportSectionMapper extends BaseMapper<ReportSection> {

    default List<ReportSection> findByReportId(Long reportId) {
        return selectList(new LambdaQueryWrapper<ReportSection>()
                .eq(ReportSection::getReportId, reportId)
                .orderByAsc(ReportSection::getId));
    }
}
