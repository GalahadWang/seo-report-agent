package com.seo.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 报告与模型配置。Claude 的 key 为空时，路由把英文报告交给 backup。
 * 三个 key 都空，或 mock-enabled 为 true 时，不调用真实模型。
 */
@ConfigurationProperties(prefix = "seo")
public class SeoProperties {

    private final Report report = new Report();
    private final Llm llm = new Llm();

    public Report getReport() {
        return report;
    }

    public Llm getLlm() {
        return llm;
    }

    public static class Report {
        /** 打开后不调真实模型，返回固定假数据。 */
        private boolean mockEnabled;

        public boolean isMockEnabled() {
            return mockEnabled;
        }

        public void setMockEnabled(boolean mockEnabled) {
            this.mockEnabled = mockEnabled;
        }
    }

    public static class Llm {
        private final Model deepseek = new Model();
        private final Model claude = new Model();
        private final Model backup = new Model();

        public Model getDeepseek() {
            return deepseek;
        }

        public Model getClaude() {
            return claude;
        }

        public Model getBackup() {
            return backup;
        }
    }

    public static class Model {
        private String apiKey = "";
        private String baseUrl = "";
        private String model = "";

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }
    }
}
