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
 * M4 课程基线数据加载器（内存模式，与 V8 + V11 迁移保持一致）。
 * 课程体系为建设期预置交付物（AC-17/INV-05）：8 门课 / 23 个知识点 / 6 个覆盖全环节的项目案例。
 * 幂等加载，不覆盖运行时已有数据；知识点 tag_id 留空并显式 UNMAPPED（AC-18，
 * 映射须由 KnowledgePointMappingService 依据真实技能标签回填，不以空映射冒充已关联）。
 */
@Component
public class CurriculumBaseline {

    /** 课程目录：课程名 / 类别 / 描述 / 知识点。与 V11 迁移逐条对应，避免两种模式看到不同体系。 */
    private static final String[][] CATALOG = {
            {"AI 协同软件开发", "专业核心课",
                    "面向长三角软件与信息技术服务业的 AI 协同课程体系（基线交付物）",
                    "软件需求分析与设计|AI 辅助编码与测试|AI 协同研发流程"},
            {"程序设计基础（Java）", "专业基础课",
                    "Java 语法、面向对象与集合并发，专业能力底座",
                    "Java 语言基础|Python 数据处理|算法与数据结构"},
            {"Web 前端开发技术", "专业核心课",
                    "Vue 组件化、交互编程与前后端分离联调",
                    "Vue 组件化开发|前端交互编程|前后端分离与接口联调"},
            {"数据库技术应用", "专业核心课",
                    "SQL 优化、MySQL 事务索引与缓存中间件",
                    "SQL 查询与优化|MySQL 索引与事务|缓存与消息中间件"},
            {"微服务与云原生架构", "专业核心课",
                    "Spring Boot 微服务、容器化与 Kubernetes 编排",
                    "Spring Boot 微服务开发|容器化部署|Kubernetes 编排与运维"},
            {"软件测试与质量保障", "专业核心课",
                    "自动化测试、持续集成与性能安全测试",
                    "自动化测试|持续集成与交付|性能与安全测试"},
            {"数据分析与机器学习应用", "专业拓展课",
                    "数据分析、机器学习建模与大数据处理",
                    "数据分析与可视化|机器学习建模|大数据处理"},
            {"需求分析与产品设计", "专业基础课",
                    "需求调研、原型交互与产品协作",
                    "需求调研与用户故事|原型与交互设计|项目协作与版本管理"}
    };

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
        if (courses.findAll().isEmpty()) {
            long courseId = 1L;
            for (String[] row : CATALOG) {
                Course course = new Course();
                course.setId(courseId++);
                course.setCourseName(row[0]);
                course.setCourseType(row[1]);
                course.setDescription(row[2]);
                course.setStatus("ACTIVE");
                courses.save(course);
            }
        }

        if (points.findAll().isEmpty()) {
            long pointId = 1L;
            long courseId = 1L;
            for (String[] row : CATALOG) {
                for (String pointName : row[3].split("\\|")) {
                    KnowledgePoint point = new KnowledgePoint();
                    point.setId(pointId++);
                    point.setPointName(pointName);
                    point.setCourseId(courseId);
                    point.setTagId(null);
                    point.setMappingStatus("UNMAPPED");
                    point.setMappingNote("尚未与技能分析结果对齐：先执行采集并生成技能标签");
                    points.save(point);
                }
                courseId++;
            }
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
