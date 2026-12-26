package com.seo.agent.router;

import com.seo.agent.client.BackupModelClient;
import com.seo.agent.client.ClaudeClient;
import com.seo.agent.client.DeepSeekClient;
import com.seo.agent.client.MockReportModelClient;
import com.seo.agent.client.ReportModelClient;
import com.seo.agent.config.SeoProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ModelRouterTest {

    private SeoProperties properties;
    private DeepSeekClient deepSeekClient;
    private ClaudeClient claudeClient;
    private BackupModelClient backupModelClient;
    private MockReportModelClient mockReportModelClient;
    private ModelRouter router;

    @BeforeEach
    void setUp() {
        properties = new SeoProperties();
        deepSeekClient = mock(DeepSeekClient.class);
        claudeClient = mock(ClaudeClient.class);
        backupModelClient = mock(BackupModelClient.class);
        mockReportModelClient = mock(MockReportModelClient.class);
        router = new ModelRouter(properties, deepSeekClient, claudeClient, backupModelClient, mockReportModelClient);
    }

    @Test
    void chineseUsesDeepSeekWhenConfigured() {
        properties.getLlm().getDeepseek().setApiKey("deepseek-key");

        ReportModelClient client = router.resolve("zh");

        assertThat(client).isSameAs(deepSeekClient);
    }

    @Test
    void englishUsesClaudeWhenConfigured() {
        properties.getLlm().getClaude().setApiKey("claude-key");
        properties.getLlm().getBackup().setApiKey("backup-key");

        ReportModelClient client = router.resolve("en");

        assertThat(client).isSameAs(claudeClient);
    }

    @Test
    void englishFallsBackWhenClaudeKeyMissing() {
        properties.getLlm().getDeepseek().setApiKey("deepseek-key");
        properties.getLlm().getBackup().setApiKey("backup-key");

        ReportModelClient client = router.resolve("en");

        assertThat(client).isSameAs(backupModelClient);
    }

    @Test
    void mockSwitchOverridesLanguageRouting() {
        properties.getReport().setMockEnabled(true);
        properties.getLlm().getDeepseek().setApiKey("deepseek-key");

        ReportModelClient client = router.resolve("zh");

        assertThat(client).isSameAs(mockReportModelClient);
    }

    @Test
    void noApiKeyUsesMockSoTheAppCanRunLocally() {
        ReportModelClient client = router.resolve("zh");

        assertThat(client).isSameAs(mockReportModelClient);
    }

    @Test
    void backupIsAvailableWhenPrimaryIsDeepSeek() {
        properties.getLlm().getDeepseek().setApiKey("deepseek-key");
        properties.getLlm().getBackup().setApiKey("backup-key");

        assertThat(router.resolveBackup("zh")).contains(backupModelClient);
    }

    @Test
    void mockModeDoesNotFallBack() {
        properties.getReport().setMockEnabled(true);
        properties.getLlm().getBackup().setApiKey("backup-key");

        assertThat(router.resolveBackup("zh")).isEmpty();
    }

    @Test
    void noSecondFallbackWhenPrimaryIsAlreadyBackup() {
        properties.getLlm().getBackup().setApiKey("backup-key");

        assertThat(router.resolve("en")).isSameAs(backupModelClient);
        assertThat(router.resolveBackup("en")).isEmpty();
    }
}
