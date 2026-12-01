package com.njivt.talent.curriculum.config;

import com.njivt.talent.curriculum.domain.Course;
import com.njivt.talent.curriculum.domain.KnowledgePoint;
import com.njivt.talent.curriculum.domain.ProjectCase;
import com.njivt.talent.curriculum.repository.CourseRepository;
import com.njivt.talent.curriculum.repository.KnowledgePointRepository;
import com.njivt.talent.curriculum.repository.ProjectCaseRepository;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

/**
 * M4 课程基线数据加载器（内存仓储，与 V8 迁移保持一致）。
 * 课程体系为建设期预置交付物（AC-17/INV-05），幂等加载，不覆盖运行时已有数据。
 * 技能点 tag_id 留空显式 UNMAPPED（AC-18：不以空映射冒充已关联，待技能分析结果回填）。
 */
@Component
public class CurriculumBaseline {

    private final CourseRepository courses;
    private final KnowledgePointRepository points;
    private final ProjectCaseRepository cases;

    public CurriculumBaseline(CourseRepository courses, KnowledgePointRepository points,
                              ProjectCaseRepository cases) {
        this.courses = courses;
        this.points = points;
        this.cases = cases;
    }

    @PostConstruct
    public void load() {
        Long courseId = 1L;
        boolean hasCourse = courses.findAll().stream()
                .anyMatch(c -> "AI 协同软件开发".equals(c.getCourseName()));
        if (!hasCourse) {
            Course c = new Course();
            c.setId(courseId);
            c.setCourseName("AI 协同软件开发");
            c.setCourseType("专业核心课");
            c.setDescription("面向长三角软件与信息技术服务业的 AI 协同课程体系（基线交付物）");
            c.setStatus("ACTIVE");
            courses.save(c);
        } else {
            courseId = courses.findAll().stream()
                    .filter(c -> "AI 协同软件开发".equals(c.getCourseName()))
                    .findFirst().map(Course::getId).orElse(1L);
        }

        if (points.findAll().isEmpty()) {
            KnowledgePoint kp1 = new KnowledgePoint();
            kp1.setPointName("软件需求分析与设计");
            kp1.setCourseId(courseId);
            kp1.setTagId(null);
            kp1.setMappingStatus("UNMAPPED");
            points.save(kp1);
            KnowledgePoint kp2 = new KnowledgePoint();
            kp2.setPointName("AI 辅助编码与测试");
            kp2.setCourseId(courseId);
            kp2.setTagId(null);
            kp2.setMappingStatus("UNMAPPED");
            points.save(kp2);
        }

        if (cases.findAll().isEmpty()) {
            String[][] baseline = {
                    {"需求分析和原型设计案例", "需求"},
                    {"系统架构设计案例", "设计"},
                    {"协同编码实现案例", "编码"},
                    {"自动化测试案例", "测试"},
                    {"容器化部署案例", "部署"},
                    {"系统运维监控案例", "运维"}
            };
            long id = 1L;
            for (String[] row : baseline) {
                ProjectCase pc = new ProjectCase();
                pc.setId(id++);
                pc.setCaseName(row[0]);
                pc.setPhase(row[1]);
                cases.save(pc);
            }
        }
    }
}
