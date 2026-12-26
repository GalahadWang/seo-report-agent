package com.seo.agent.router;

import com.seo.agent.client.BackupModelClient;
import com.seo.agent.client.ClaudeClient;
import com.seo.agent.client.DeepSeekClient;
import com.seo.agent.client.MockReportModelClient;
import com.seo.agent.client.ReportModelClient;
import com.seo.agent.config.SeoProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 按报告语言选模型。中文走 DeepSeek；英文优先 Claude，没配 key 就走备用模型。
 * mock 打开或三个 key 都空时，一律返回假数据，避免本地启动去打真实接口。
 */
@Component
public class ModelRouter {

    private static final Logger log = LoggerFactory.getLogger(ModelRouter.class);

    private final SeoProperties properties;
    private final DeepSeekClient deepSeekClient;
    private final ClaudeClient claudeClient;
    private final BackupModelClient backupModelClient;
    private final MockReportModelClient mockReportModelClient;

    public ModelRouter(
            SeoProperties properties,
            DeepSeekClient deepSeekClient,
            ClaudeClient claudeClient,
            BackupModelClient backupModelClient,
            MockReportModelClient mockReportModelClient) {
        this.properties = properties;
        this.deepSeekClient = deepSeekClient;
        this.claudeClient = claudeClient;
        this.backupModelClient = backupModelClient;
        this.mockReportModelClient = mockReportModelClient;
    }

    public ReportModelClient resolve(String language) {
        if (useMock()) {
            log.info("使用 mock 模型，language={}", language);
            return mockReportModelClient;
        }
        if ("en".equalsIgnoreCase(language)) {
            if (properties.getLlm().getClaude().configured()) {
                log.info("英文报告使用 Claude");
                return claudeClient;
            }
            if (properties.getLlm().getBackup().configured()) {
                log.info("未配置 Claude，英文报告改走备用模型");
                return backupModelClient;
            }
            log.info("英文报告没有可用模型，改用 mock");
            return mockReportModelClient;
        }
        if (properties.getLlm().getDeepseek().configured()) {
            log.info("中文报告使用 DeepSeek");
            return deepSeekClient;
        }
        if (properties.getLlm().getBackup().configured()) {
            log.info("未配置 DeepSeek，中文报告改走备用模型");
            return backupModelClient;
        }
        log.info("中文报告没有可用模型，改用 mock");
        return mockReportModelClient;
    }

    /**
     * 返回该语言的备用模型。mock 不降级；主模型已经是备用模型时也不再切一次。
     */
    public Optional<ReportModelClient> resolveBackup(String language) {
        if (useMock()) {
            log.info("mock 模式不降级，language={}", language);
            return Optional.empty();
        }
        if (!properties.getLlm().getBackup().configured()) {
            log.info("未配置备用模型，无法降级，language={}", language);
            return Optional.empty();
        }
        ReportModelClient primary = resolve(language);
        if (primary == backupModelClient) {
            log.info("主模型已经是备用模型，不再降级，language={}", language);
            return Optional.empty();
        }
        log.info("备用模型可用，language={} backup={}", language, backupModelClient.name());
        return Optional.of(backupModelClient);
    }

    private boolean useMock() {
        if (properties.getReport().isMockEnabled()) {
            return true;
        }
        return !properties.getLlm().getDeepseek().configured()
                && !properties.getLlm().getClaude().configured()
                && !properties.getLlm().getBackup().configured();
    }
}
