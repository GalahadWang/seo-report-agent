package com.seo.agent.client;

import org.springframework.stereotype.Component;

/**
 * 没有 API key 或打开 mock 开关时使用。返回固定 JSON，保证本地不连模型也能把流程跑通。
 */
@Component
public class MockReportModelClient implements ReportModelClient {

    static final String FIXED_CONTENT = """
            {"title":"Mock section","content":"This is fixed mock text. Numbers are calculated by code, not by the model.","highlights":["mock"]}
            """;

    @Override
    public String name() {
        return "mock";
    }

    @Override
    public ModelReply generate(String prompt) {
        return new ModelReply(FIXED_CONTENT.trim(), name(), 0, 0, 1L);
    }
}
