package com.njivt.talent.curriculum;

import com.njivt.talent.curriculum.domain.Course;
import com.njivt.talent.curriculum.domain.KnowledgePoint;
import com.njivt.talent.curriculum.domain.ProjectCase;
import com.njivt.talent.curriculum.repository.CourseRepository;
import com.njivt.talent.curriculum.repository.InMemoryCourseRepository;
import com.njivt.talent.curriculum.repository.InMemoryKnowledgePointRepository;
import com.njivt.talent.curriculum.repository.InMemoryProjectCaseRepository;
import com.njivt.talent.curriculum.repository.KnowledgePointRepository;
import com.njivt.talent.curriculum.repository.ProjectCaseRepository;
import com.njivt.talent.curriculum.service.CurriculumService;
import com.njivt.talent.curriculum.service.CurriculumService.DeliveryCheck;
import com.njivt.talent.curriculum.service.CurriculumService.KnowledgePointView;
import com.njivt.talent.curriculum.service.CurriculumService.ProjectCaseCoverage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-037/T-038 AC-17/18/19 交付检查测试（先证后码）。
 * - AC-17：课程体系至少 1 套（INV-05）
 * - AC-18：知识技能点与技能分析结果衔接；映射缺失显式标记，不以空映射冒充
 * - AC-19：项目案例覆盖软件工程全环节；缺环节显式标注
 */
class CurriculumDeliveryTest {

    private static final Set<Long> KNOWN_TAGS = new HashSet<>(Arrays.asList(1L, 2L, 3L));
    private static final Set<Long> EMPTY_TAGS = Collections.emptySet();

    private CourseRepository courses;
    private KnowledgePointRepository points;
    private ProjectCaseRepository cases;

    @BeforeEach
    void setUp() {
        courses = new InMemoryCourseRepository();
        points = new InMemoryKnowledgePointRepository();
        cases = new InMemoryProjectCaseRepository();
    }

    private CurriculumService service(Set<Long> knownTags) {
        return new CurriculumService(courses, points, cases, knownTags::contains);
    }

    @Test
    void AC_17_课程体系至少1套() {
        DeliveryCheck empty = service(KNOWN_TAGS).deliveryCheck();
        assertFalse(empty.isPassed(), "无课程体系时不得视为达标（INV-05）");
        assertTrue(empty.getIssues().stream().anyMatch(s -> s.contains("课程体系")),
                "缺口须显式提示课程体系未建成");

        Course c = new Course();
        c.setId(1L);
        c.setCourseName("AI 协同开发");
        c.setStatus("ACTIVE");
        courses.save(c);

        DeliveryCheck withCourse = service(KNOWN_TAGS).deliveryCheck();
        assertFalse(withCourse.getIssues().stream().anyMatch(s -> s.contains("课程体系")),
                "存在 ACTIVE 课程时不应再有课程体系缺口");
    }

    @Test
    void AC_17_ARCHIVED课程不算交付() {
        Course c = new Course();
        c.setId(1L);
        c.setCourseName("旧课程");
        c.setStatus("ARCHIVED");
        courses.save(c);

        DeliveryCheck check = service(KNOWN_TAGS).deliveryCheck();
        assertFalse(check.isPassed(), "仅 ARCHIVED 课程不可充数（INV-05）");
        assertTrue(check.getIssues().stream().anyMatch(s -> s.contains("课程体系")));
    }

    @Test
    void AC_18_技能点映射已存在技能标签时为MAPPED() {
        Course c = new Course();
        c.setId(1L);
        c.setCourseName("AI 协同开发");
        c.setStatus("ACTIVE");
        courses.save(c);

        KnowledgePoint kp = new KnowledgePoint();
        kp.setId(1L);
        kp.setPointName("Java 后端开发");
        kp.setCourseId(1L);
        kp.setTagId(2L);
        points.save(kp);

        KnowledgePointView view = service(KNOWN_TAGS).listKnowledgePoints().get(0);
        assertEquals("MAPPED", view.getMappingStatus(), "标签存在时映射为 MAPPED");
        assertEquals("Java 后端开发", view.getPointName());
    }

    @Test
    void AC_18_技能标签不存在时显式标记UNMAPPED不冒充() {
        Course c = new Course();
        c.setId(1L);
        c.setCourseName("AI 协同开发");
        c.setStatus("ACTIVE");
        courses.save(c);

        KnowledgePoint kp = new KnowledgePoint();
        kp.setId(1L);
        kp.setPointName("未映射技能点");
        kp.setCourseId(1L);
        kp.setTagId(999L); // 技能标签库不存在
        points.save(kp);

        KnowledgePointView view = service(EMPTY_TAGS).listKnowledgePoints().get(0);
        assertEquals("UNMAPPED", view.getMappingStatus(), "标签不存在时须显式标记 UNMAPPED");
        assertNotNull(view.getMappingNote(), "映射缺失须有显式说明，不以空映射冒充已关联");
        assertTrue(view.getMappingNote().contains("技能标签"), "说明中应指向技能标签库");

        DeliveryCheck check = service(EMPTY_TAGS).deliveryCheck();
        assertFalse(check.isPassed(), "映射缺失时交付检查不通过（AC-18）");
        assertTrue(check.getIssues().stream().anyMatch(s -> s.contains("映射")));
    }

    @Test
    void AC_19_项目案例覆盖软件工程全环节() {
        for (String phase : Arrays.asList("需求", "设计", "编码", "测试", "部署", "运维")) {
            ProjectCase pc = new ProjectCase();
            pc.setId((long) phase.hashCode());
            pc.setCaseName("案例-" + phase);
            pc.setPhase(phase);
            cases.save(pc);
        }

        ProjectCaseCoverage coverage = service(KNOWN_TAGS).projectCaseCoverage();
        assertTrue(coverage.isFullCoverage(), "六环节齐全应判定全覆盖");
        assertTrue(coverage.getMissingPhases().isEmpty());
        assertEquals(6, coverage.getCoveredPhases().size());
    }

    @Test
    void AC_19_缺少环节时显式标注缺口() {
        for (String phase : Arrays.asList("需求", "设计", "编码")) {
            ProjectCase pc = new ProjectCase();
            pc.setId((long) phase.hashCode());
            pc.setCaseName("案例-" + phase);
            pc.setPhase(phase);
            cases.save(pc);
        }

        ProjectCaseCoverage coverage = service(KNOWN_TAGS).projectCaseCoverage();
        assertFalse(coverage.isFullCoverage(), "环节不全不得判定达标");
        assertEquals(new HashSet<>(Arrays.asList("测试", "部署", "运维")),
                new HashSet<>(coverage.getMissingPhases()), "须显式列出缺失环节");

        DeliveryCheck check = service(KNOWN_TAGS).deliveryCheck();
        assertFalse(check.isPassed());
        assertTrue(check.getIssues().stream().anyMatch(s -> s.contains("环节")));
    }
}
