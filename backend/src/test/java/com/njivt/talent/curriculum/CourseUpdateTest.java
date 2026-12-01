package com.njivt.talent.curriculum;

import com.njivt.talent.curriculum.domain.Course;
import com.njivt.talent.curriculum.domain.CourseUpdate;
import com.njivt.talent.curriculum.repository.CourseRepository;
import com.njivt.talent.curriculum.repository.CourseUpdateRepository;
import com.njivt.talent.curriculum.repository.InMemoryCourseRepository;
import com.njivt.talent.curriculum.repository.InMemoryCourseUpdateRepository;
import com.njivt.talent.curriculum.service.CourseUpdateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-039/T-040 INV-10 课程更新建议审批测试（先证后码）。
 * - 教师提交后为 PENDING，未审批不得生效（课程描述不变）
 * - 专业负责人审批 APPROVED 后更新生效（课程描述更新）
 * - 拒绝 REJECTED 不生效
 */
class CourseUpdateTest {

    private CourseRepository courses;
    private CourseUpdateRepository updates;
    private CourseUpdateService service;

    @BeforeEach
    void setUp() {
        courses = new InMemoryCourseRepository();
        updates = new InMemoryCourseUpdateRepository();
        service = new CourseUpdateService(courses, updates);

        Course c = new Course();
        c.setId(1L);
        c.setCourseName("AI 协同开发");
        c.setDescription("原描述");
        c.setStatus("ACTIVE");
        courses.save(c);
    }

    @Test
    void INV_10_提交后为PENDING未审批不生效() {
        CourseUpdate u = service.submit(1L, 10L, "将描述更新为：新增大模型应用模块");
        assertEquals("PENDING", u.getStatus(), "提交后应为 PENDING");
        assertNotNull(u.getId());
        assertEquals("原描述", findCourse(1L).getDescription(), "未审批时课程描述不得改变（INV-10）");
    }

    @Test
    void INV_10_审批通过后更新生效() {
        CourseUpdate u = service.submit(1L, 10L, "将描述更新为：新增大模型应用模块");
        CourseUpdate approved = service.approve(u.getId(), 20L);

        assertEquals("APPROVED", approved.getStatus());
        assertEquals(20L, approved.getApproverId());
        assertNotNull(approved.getApprovedAt());
        assertEquals("将描述更新为：新增大模型应用模块", findCourse(1L).getDescription(),
                "审批后更新生效（INV-10）");
    }

    @Test
    void INV_10_拒绝后不生效() {
        CourseUpdate u = service.submit(1L, 10L, "将描述更新为：新内容");
        CourseUpdate rejected = service.reject(u.getId(), 20L);

        assertEquals("REJECTED", rejected.getStatus());
        assertEquals("原描述", findCourse(1L).getDescription(), "拒绝后不得生效");
    }

    @Test
    void INV_10_审批不存在的建议显式失败() {
        assertThrows(IllegalArgumentException.class, () -> service.approve(999L, 20L),
                "审批不存在的建议须显式失败，不臆造结果");
    }

    @Test
    void INV_10_重复审批显式失败() {
        CourseUpdate u = service.submit(1L, 10L, "更新内容");
        service.approve(u.getId(), 20L);
        assertThrows(IllegalStateException.class, () -> service.approve(u.getId(), 20L),
                "已审批建议不得重复审批");
    }

    @Test
    void INV_10_课程不存在时提交显式失败() {
        assertThrows(IllegalArgumentException.class, () -> service.submit(999L, 10L, "内容"),
                "课程不存在时提交须显式失败");
    }

    private Course findCourse(Long id) {
        return courses.findAll().stream().filter(c -> c.getId().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalStateException("测试课程不存在: " + id));
    }
}
