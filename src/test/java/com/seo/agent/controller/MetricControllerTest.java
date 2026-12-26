package com.seo.agent.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:seo-metrics-api;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class MetricControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void metricsReturnsComputedTrafficDropAndTwelveMonthTrend() throws Exception {
        mockMvc.perform(get("/metrics")
                        .param("clientId", "1")
                        .param("month", "2026-09-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthOverMonth.organicTraffic.current").value(7000))
                .andExpect(jsonPath("$.monthOverMonth.organicTraffic.baseline").value(10000))
                .andExpect(jsonPath("$.trend", hasSize(12)));
    }
}
