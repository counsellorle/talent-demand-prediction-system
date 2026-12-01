package com.njivt.talent.curriculum;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.curriculum.domain.Adjustment;
import com.njivt.talent.curriculum.repository.AdjustmentRepository;
import com.njivt.talent.curriculum.repository.InMemoryAdjustmentRepository;
import com.njivt.talent.curriculum.repository.InMemoryReportRepository;
import com.njivt.talent.curriculum.service.AdjustmentService;
import com.njivt.talent.curriculum.service.AnnualReportService;
import com.njivt.talent.curriculum.web.AdjustmentController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Arrays;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * T-041/T-042/T-043 API 契约测试（先证后码）：
 * GET /adjustments、POST /adjustments/{id}/confirm、GET /adjustments/annual-check、
 * POST /reports/annual/generate、GET /reports/annual/{year}。
 */
class AdjustmentApiTest {

    private MockMvc mvc;
    private final ObjectMapper mapper = new ObjectMapper();
    private AdjustmentService adjustmentService;

    @BeforeEach
    void setUp() {
        AdjustmentRepository repo = new InMemoryAdjustmentRepository();
        adjustmentService = new AdjustmentService(repo);
        AnnualReportService reportService = new AnnualReportService(adjustmentService,
                new InMemoryReportRepository());
        mvc = MockMvcBuilders.standaloneSetup(
                new AdjustmentController(adjustmentService, reportService)).build();
    }

    @Test
    void AC_20_查询调整建议列表可用() throws Exception {
        mvc.perform(get("/api/v1/adjustments").param("year", "2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void AC_21_年度检查端点显式暴露缺口() throws Exception {
        mvc.perform(get("/api/v1/adjustments/annual-check").param("year", "2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.passed").value(false))
                .andExpect(jsonPath("$.data.gap").value(4))
                .andExpect(jsonPath("$.data.message").value(org.hamcrest.Matchers.containsString("缺口")));
    }

    @Test
    void AC_20_确认建议后计入年度检查() throws Exception {
        String json = "{\"year\":2026,\"suggestion\":\"建议1\","
                + "\"projectList\":[\"项目A\"],\"sourceRefs\":[\"公开招聘平台\"]}";
        String body = mvc.perform(post("/api/v1/adjustments")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn().getResponse().getContentAsString();
        Long id = mapper.readTree(body).get("data").get("id").asLong();

        mvc.perform(post("/api/v1/adjustments/" + id + "/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmerId\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mvc.perform(get("/api/v1/adjustments/annual-check").param("year", "2026"))
                .andExpect(jsonPath("$.data.confirmedCount").value(1))
                .andExpect(jsonPath("$.data.gap").value(3));
    }

    @Test
    void AC_22_年度报告生成端点可用() throws Exception {
        mvc.perform(post("/api/v1/reports/annual/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"year\":2026}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.year").value(2026))
                .andExpect(jsonPath("$.data.sourceRefs").isArray());
    }
}
