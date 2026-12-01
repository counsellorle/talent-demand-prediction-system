package com.njivt.talent.curriculum.config;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.repository.SkillTagRepository;
import com.njivt.talent.curriculum.repository.AdjustmentRepository;
import com.njivt.talent.curriculum.repository.CourseRepository;
import com.njivt.talent.curriculum.repository.CourseUpdateRepository;
import com.njivt.talent.curriculum.repository.InMemoryAdjustmentRepository;
import com.njivt.talent.curriculum.repository.InMemoryCourseRepository;
import com.njivt.talent.curriculum.repository.InMemoryCourseUpdateRepository;
import com.njivt.talent.curriculum.repository.InMemoryKnowledgePointRepository;
import com.njivt.talent.curriculum.repository.InMemoryProjectCaseRepository;
import com.njivt.talent.curriculum.repository.InMemoryReportRepository;
import com.njivt.talent.curriculum.repository.KnowledgePointRepository;
import com.njivt.talent.curriculum.repository.ProjectCaseRepository;
import com.njivt.talent.curriculum.repository.ReportRepository;
import com.njivt.talent.curriculum.service.AdjustmentService;
import com.njivt.talent.curriculum.service.AnnualReportService;
import com.njivt.talent.curriculum.service.CourseUpdateService;
import com.njivt.talent.curriculum.service.CurriculumService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.function.Predicate;

/**
 * M4 课程与调整域装配。仓储用内存实现（与 M3 一致，无 MySQL 亦可验证业务逻辑）；
 * 知识技能点的映射判定接入 AI 域 SkillTagRepository（ADR-02 模块内 Bean 调用）。
 */
@Configuration
public class CurriculumConfig {

    @Bean
    public CourseRepository courseRepository() {
        return new InMemoryCourseRepository();
    }

    @Bean
    public KnowledgePointRepository knowledgePointRepository() {
        return new InMemoryKnowledgePointRepository();
    }

    @Bean
    public ProjectCaseRepository projectCaseRepository() {
        return new InMemoryProjectCaseRepository();
    }

    /** 技能标签存在性判定门面：接入 skill_tag 仓储（ADR-02）。 */
    @Bean
    public Predicate<Long> skillTagExists(SkillTagRepository skillTagRepository) {
        return id -> {
            if (id == null) return false;
            java.util.Optional<SkillTag> tag = skillTagRepository.findById(id);
            return tag.isPresent();
        };
    }

    @Bean
    public CurriculumService curriculumService(CourseRepository courses, KnowledgePointRepository points,
                                               ProjectCaseRepository cases, Predicate<Long> skillTagExists) {
        return new CurriculumService(courses, points, cases, skillTagExists);
    }

    @Bean
    public CourseUpdateRepository courseUpdateRepository() {
        return new InMemoryCourseUpdateRepository();
    }

    @Bean
    public CourseUpdateService courseUpdateService(CourseRepository courses, CourseUpdateRepository updates) {
        return new CourseUpdateService(courses, updates);
    }

    @Bean
    public AdjustmentRepository adjustmentRepository() {
        return new InMemoryAdjustmentRepository();
    }

    @Bean
    public AdjustmentService adjustmentService(AdjustmentRepository repo) {
        return new AdjustmentService(repo);
    }

    @Bean
    public ReportRepository reportRepository() {
        return new InMemoryReportRepository();
    }

    @Bean
    public AnnualReportService annualReportService(AdjustmentService adjustmentService, ReportRepository reports) {
        return new AnnualReportService(adjustmentService, reports);
    }
}
