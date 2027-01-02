package com.seo.agent.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:seo-api;DB_CLOSE_DELAY=-1",
        // 本机如果配了真实 key，接口测试仍走 mock，避免打到外部模型。
        "seo.report.mock-enabled=true"
})
@AutoConfigureMockMvc
class ReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void generateThenGetReturnsTheSameReport() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/reports/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":1,"month":"2026-09","language":"zh"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.clientId").value(1))
                .andExpect(jsonPath("$.language").value("zh"))
                .andExpect(jsonPath("$.metrics.monthOverMonth.organicTraffic.current").value(7000))
                .andExpect(jsonPath("$.sections", hasSize(4)))
                .andExpect(jsonPath("$.sections[0].modelName").value("mock"))
                .andExpect(jsonPath("$.sections[0].highlights[0]").value("mock"))
                .andReturn();

        JsonNode body = jsonMapper.readTree(created.getResponse().getContentAsString());
        long id = body.get("id").asLong();

        mockMvc.perform(get("/api/reports/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.sections", hasSize(4)));
    }

    @Test
    void missingReportReturns404() throws Exception {
        mockMvc.perform(get("/api/reports/99999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void generateRejectsBlankLanguage() throws Exception {
        mockMvc.perform(post("/api/reports/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":1,"month":"2026-09","language":""}
                                """))
                .andExpect(status().isBadRequest());
    }
}
