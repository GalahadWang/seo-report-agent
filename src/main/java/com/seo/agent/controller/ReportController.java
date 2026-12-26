package com.seo.agent.controller;

import com.seo.agent.dto.GenerateReportRequest;
import com.seo.agent.dto.ReportResponse;
import com.seo.agent.service.ReportGenerationService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private final ReportGenerationService reportGenerationService;

    public ReportController(ReportGenerationService reportGenerationService) {
        this.reportGenerationService = reportGenerationService;
    }

    @PostMapping("/generate")
    public ReportResponse generate(@Valid @RequestBody GenerateReportRequest request) {
        log.info("收到生成报告请求 clientId={} month={} language={}",
                request.clientId(), request.month(), request.language());
        ReportResponse response = reportGenerationService.generate(
                request.clientId(), request.month(), request.language());
        log.info("生成报告请求结束 id={} status={}", response.id(), response.status());
        return response;
    }

    @GetMapping("/{id}")
    public ReportResponse get(@PathVariable Long id) {
        log.info("查询报告 id={}", id);
        return reportGenerationService.get(id);
    }
}
