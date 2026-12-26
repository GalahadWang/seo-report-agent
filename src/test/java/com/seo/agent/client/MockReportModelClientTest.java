package com.seo.agent.client;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MockReportModelClientTest {

    @Test
    void returnsFixedContentWithoutCallingARealModel() {
        MockReportModelClient client = new MockReportModelClient();

        ModelReply reply = client.generate("any prompt");

        assertThat(reply.model()).isEqualTo("mock");
        assertThat(reply.content()).contains("\"title\"");
        assertThat(reply.content()).contains("fixed mock text");
        assertThat(reply.promptTokens()).isZero();
    }
}
