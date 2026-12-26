package com.seo.agent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record GenerateReportRequest(
        @NotNull Long clientId,
        @NotBlank String month,
        @NotBlank String language) {
}
