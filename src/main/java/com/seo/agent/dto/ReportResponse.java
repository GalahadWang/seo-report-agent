package com.seo.agent.dto;

import com.seo.agent.enums.ReportStatus;
import com.seo.agent.enums.SectionKey;
import com.seo.agent.enums.SectionStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ReportResponse(
        Long id,
        Long clientId,
        LocalDate statMonth,
        String language,
        ReportStatus status,
        String metricsJson,
        LocalDateTime createdAt,
        List<SectionResponse> sections) {

    public record SectionResponse(
            SectionKey sectionKey,
            String title,
            String content,
            String highlightsJson,
            String modelName,
            Integer retryCount,
            Long latencyMs,
            SectionStatus status) {
    }
}
