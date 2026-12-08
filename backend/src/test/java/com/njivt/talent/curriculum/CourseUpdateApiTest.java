package com.njivt.talent.curriculum;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.curriculum.domain.Course;
import com.njivt.talent.curriculum.repository.CourseRepository;
import com.njivt.talent.curriculum.repository.InMemoryCourseRepository;
import com.njivt.talent.curriculum.repository.InMemoryCourseUpdateRepository;
import com.njivt.talent.curriculum.service.CourseUpdateService;
import com.njivt.talent.curriculum.web.CourseUpdateController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.njivt.talent.common.web.GlobalExceptionHandler;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * T-039/T-040 API 契约测试（先证后码）：
 * POST /course-updates、POST /course-updates/{id}/approve、GET /course-updates。
 */
class CourseUpdateApiTest {

    private MockMvc mvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        CourseRepository courses = new InMemoryCourseRepository();
        Course c = new Course();
        c.setId(1L);
        c.setCourseName("AI 协同开发");
        c.setDescription("原描述");
        c.setStatus("ACTIVE");
        courses.save(c);
        CourseUpdateService service = new CourseUpdateService(courses, new InMemoryCourseUpdateRepository());
        mvc = MockMvcBuilders.standaloneSetup(new CourseUpdateController(service))
                .setControllerAdvice(new GlobalExceptionHandler())   // P2：业务异常走全局处理器，按错误码给状态码
                .build();
    }

    @Test
    void INV_10_提交建议端点返回PENDING() throws Exception {
        String json = "{\"courseId\":1,\"proposerId\":10,\"proposal\":\"新增大模型应用模块\"}";
        mvc.perform(post("/api/v1/course-updates")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void INV_10_审批端点返回APPROVED() throws Exception {
        String submit = "{\"courseId\":1,\"proposerId\":10,\"proposal\":\"新增大模型应用模块\"}";
        String body = mvc.perform(post("/api/v1/course-updates")
                        .contentType(MediaType.APPLICATION_JSON).content(submit))
                .andReturn().getResponse().getContentAsString();
        Long id = mapper.readTree(body).get("data").get("id").asLong();

        mvc.perform(post("/api/v1/course-updates/" + id + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approverId\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    void INV_10_查询更新建议列表可用() throws Exception {
        mvc.perform(get("/api/v1/course-updates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void INV_10_课程不存在时提交显式失败() throws Exception {
        String json = "{\"courseId\":999,\"proposerId\":10,\"proposal\":\"内容\"}";
        mvc.perform(post("/api/v1/course-updates")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())          // P2：E400 → HTTP 400（原为 200）
                .andExpect(jsonPath("$.code").value("E400"))
                .andExpect(jsonPath("$.message").exists());
    }
}
