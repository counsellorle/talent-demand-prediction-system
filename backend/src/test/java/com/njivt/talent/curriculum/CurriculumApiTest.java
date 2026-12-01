package com.njivt.talent.curriculum;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.curriculum.domain.Course;
import com.njivt.talent.curriculum.domain.KnowledgePoint;
import com.njivt.talent.curriculum.domain.ProjectCase;
import com.njivt.talent.curriculum.repository.InMemoryCourseRepository;
import com.njivt.talent.curriculum.repository.InMemoryKnowledgePointRepository;
import com.njivt.talent.curriculum.repository.InMemoryProjectCaseRepository;
import com.njivt.talent.curriculum.service.CurriculumService;
import com.njivt.talent.curriculum.web.CurriculumController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Arrays;
import java.util.HashSet;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * T-037/T-038 API 契约测试（先证后码）：
 * GET /courses、GET /knowledge-points、GET /project-cases、GET /curriculum/delivery-check。
 */
class CurriculumApiTest {

    private MockMvc mvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        InMemoryCourseRepository courses = new InMemoryCourseRepository();
        InMemoryKnowledgePointRepository points = new InMemoryKnowledgePointRepository();
        InMemoryProjectCaseRepository cases = new InMemoryProjectCaseRepository();

        Course c = new Course();
        c.setId(1L);
        c.setCourseName("AI 协同开发");
        c.setCourseType("核心课");
        c.setStatus("ACTIVE");
        courses.save(c);

        KnowledgePoint kp = new KnowledgePoint();
        kp.setId(1L);
        kp.setPointName("Java 后端开发");
        kp.setCourseId(1L);
        kp.setTagId(1L);
        points.save(kp);

        for (String phase : Arrays.asList("需求", "设计", "编码", "测试", "部署", "运维")) {
            ProjectCase pc = new ProjectCase();
            pc.setId((long) phase.hashCode());
            pc.setCaseName("案例-" + phase);
            pc.setPhase(phase);
            cases.save(pc);
        }

        CurriculumService service = new CurriculumService(courses, points, cases,
                new HashSet<>(Arrays.asList(1L))::contains);
        mvc = MockMvcBuilders.standaloneSetup(new CurriculumController(service)).build();
    }

    @Test
    void AC_17_课程列表端点可用() throws Exception {
        mvc.perform(get("/api/v1/courses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data[0].courseName").value("AI 协同开发"));
    }

    @Test
    void AC_18_知识技能点端点返回映射状态() throws Exception {
        mvc.perform(get("/api/v1/knowledge-points"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data[0].mappingStatus").value("MAPPED"));
    }

    @Test
    void AC_19_项目案例端点返回覆盖情况() throws Exception {
        mvc.perform(get("/api/v1/project-cases"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.fullCoverage").value(true))
                .andExpect(jsonPath("$.data.cases.length()").value(6));
    }

    @Test
    void AC_17_19_交付检查端点可用() throws Exception {
        mvc.perform(get("/api/v1/curriculum/delivery-check"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.passed").value(true));
    }
}
