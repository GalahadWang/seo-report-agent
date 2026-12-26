package com.seo.agent.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 报告生成拆成两个线程池。
 * 章节任务会提交模型调用并等待结果。如果共用一个池，章节线程占满后，
 * 被等待的模型调用只能排在队列里，所有线程都在等，形成线程饥饿。
 */
@Configuration
public class ReportExecutorConfig {

    public static final String SECTION_EXECUTOR = "reportSectionExecutor";
    public static final String MODEL_CALL_EXECUTOR = "modelCallExecutor";

    private final SeoProperties seoProperties;

    public ReportExecutorConfig(SeoProperties seoProperties) {
        this.seoProperties = seoProperties;
    }

    @Bean(name = SECTION_EXECUTOR)
    public ThreadPoolTaskExecutor reportSectionExecutor() {
        SeoProperties.Report report = seoProperties.getReport();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // 一份报告 4 个章节。核心线程 4，正好让一份报告的章节同时开工。
        executor.setCorePoolSize(report.getSectionCorePoolSize());
        // 允许两份报告的章节同时在跑。再多就进队列。
        executor.setMaxPoolSize(report.getSectionMaxPoolSize());
        // 章节任务会阻塞等待模型调用，队列不宜太大。
        executor.setQueueCapacity(report.getSectionQueueCapacity());
        executor.setThreadNamePrefix("report-section-");
        // 队列满时让提交方自己跑，形成反压，而不是丢掉章节。
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }

    @Bean(name = MODEL_CALL_EXECUTOR)
    public ThreadPoolTaskExecutor modelCallExecutor() {
        SeoProperties.Report report = seoProperties.getReport();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // orTimeout 不会取消底层调用。一份报告超时后，可能同时存在：
        // 4 个尚未退出的第一次调用、4 个尚未退出的重试、4 个降级调用。
        // 核心线程和最大线程都设为 16，让这些任务直接拿到线程。
        // ThreadPoolExecutor 默认先填满核心线程再进队列；核心线程太小的话，
        // 超时后仍在跑的旧调用会占满线程，降级调用只能排队，再次被 orTimeout 判失败。
        executor.setCorePoolSize(report.getModelCallCorePoolSize());
        executor.setMaxPoolSize(report.getModelCallMaxPoolSize());
        executor.setQueueCapacity(report.getModelCallQueueCapacity());
        executor.setThreadNamePrefix("model-call-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
