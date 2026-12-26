package com.seo.agent.client;

/**
 * 统一模型接口。DeepSeek、Claude、备用模型和 mock 都走这里，路由层不用关心具体厂商。
 */
public interface ReportModelClient {

    String name();

    ModelReply generate(String prompt);
}
