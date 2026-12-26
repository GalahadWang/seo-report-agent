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
        /** 单次模型调用超时。默认 20 秒；测试里可以改短。 */
        private long sectionTimeoutMs = 20_000;
        /** 章节池：一份报告 4 章，核心线程按这个数设。 */
        private int sectionCorePoolSize = 4;
        private int sectionMaxPoolSize = 8;
        private int sectionQueueCapacity = 16;
        /**
         * 模型调用池：和章节池分开，避免章节线程占满后模型调用排不上。
         * 核心线程和最大线程都设为 16：orTimeout 不会取消底层调用，超时后的旧调用仍占线程，
         * 重试和降级必须还能立刻拿到线程，不能先去排队。
         */
        private int modelCallCorePoolSize = 16;
        private int modelCallMaxPoolSize = 16;
        private int modelCallQueueCapacity = 32;

        public boolean isMockEnabled() {
            return mockEnabled;
        }

        public void setMockEnabled(boolean mockEnabled) {
            this.mockEnabled = mockEnabled;
        }

        public long getSectionTimeoutMs() {
            return sectionTimeoutMs;
        }

        public void setSectionTimeoutMs(long sectionTimeoutMs) {
            this.sectionTimeoutMs = sectionTimeoutMs;
        }

        public int getSectionCorePoolSize() {
            return sectionCorePoolSize;
        }

        public void setSectionCorePoolSize(int sectionCorePoolSize) {
            this.sectionCorePoolSize = sectionCorePoolSize;
        }

        public int getSectionMaxPoolSize() {
            return sectionMaxPoolSize;
        }

        public void setSectionMaxPoolSize(int sectionMaxPoolSize) {
            this.sectionMaxPoolSize = sectionMaxPoolSize;
        }

        public int getSectionQueueCapacity() {
            return sectionQueueCapacity;
        }

        public void setSectionQueueCapacity(int sectionQueueCapacity) {
            this.sectionQueueCapacity = sectionQueueCapacity;
        }

        public int getModelCallCorePoolSize() {
            return modelCallCorePoolSize;
        }

        public void setModelCallCorePoolSize(int modelCallCorePoolSize) {
            this.modelCallCorePoolSize = modelCallCorePoolSize;
        }

        public int getModelCallMaxPoolSize() {
            return modelCallMaxPoolSize;
        }

        public void setModelCallMaxPoolSize(int modelCallMaxPoolSize) {
            this.modelCallMaxPoolSize = modelCallMaxPoolSize;
        }

        public int getModelCallQueueCapacity() {
            return modelCallQueueCapacity;
        }

        public void setModelCallQueueCapacity(int modelCallQueueCapacity) {
            this.modelCallQueueCapacity = modelCallQueueCapacity;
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
