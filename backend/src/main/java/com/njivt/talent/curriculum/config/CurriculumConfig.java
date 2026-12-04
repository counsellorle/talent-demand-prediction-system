package com.njivt.talent.curriculum.config;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.repository.SkillTagRepository;
import com.njivt.talent.ai.tag.service.SkillEvidenceRepository;
import com.njivt.talent.curriculum.repository.AdjustmentRepository;
import com.njivt.talent.curriculum.repository.CourseRepository;
import com.njivt.talent.curriculum.repository.CourseUpdateRepository;
import com.njivt.talent.curriculum.repository.InMemoryAdjustmentRepository;
import com.njivt.talent.curriculum.repository.InMemoryCourseRepository;
import com.njivt.talent.curriculum.repository.InMemoryCourseUpdateRepository;
import com.njivt.talent.curriculum.repository.InMemoryKnowledgePointRepository;
import com.njivt.talent.curriculum.repository.InMemoryProjectCaseRepository;
import com.njivt.talent.curriculum.repository.InMemoryReportRepository;
import com.njivt.talent.curriculum.repository.JdbcAdjustmentRepository;
import com.njivt.talent.curriculum.repository.JdbcAnnualReportRepository;
import com.njivt.talent.curriculum.repository.JdbcCourseRepository;
import com.njivt.talent.curriculum.repository.JdbcCourseUpdateRepository;
import com.njivt.talent.curriculum.repository.JdbcKnowledgePointRepository;
import com.njivt.talent.curriculum.repository.JdbcProjectCaseRepository;
import com.njivt.talent.curriculum.repository.KnowledgePointRepository;
import com.njivt.talent.curriculum.repository.ProjectCaseRepository;
import com.njivt.talent.curriculum.repository.ReportRepository;
import com.njivt.talent.curriculum.service.AdjustmentDerivationService;
import com.njivt.talent.curriculum.service.AdjustmentService;
import com.njivt.talent.curriculum.service.AnnualReportService;
import com.njivt.talent.curriculum.service.CourseUpdateService;
import com.njivt.talent.curriculum.service.CurriculumService;
import com.njivt.talent.curriculum.service.KnowledgePointMappingService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.function.Predicate;

/**
 * M4 课程与调整域装配。仓储用内存实现（与 M3 一致，无 MySQL 亦可验证业务逻辑）；
 * 知识技能点的映射判定接入 AI 域 SkillTagRepository（ADR-02 模块内 Bean 调用）。
 */
@Configuration
public class CurriculumConfig {

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public CourseRepository jdbcCourseRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcCourseRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public CourseRepository courseRepository() {
        return new InMemoryCourseRepository();
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public KnowledgePointRepository jdbcKnowledgePointRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcKnowledgePointRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public KnowledgePointRepository knowledgePointRepository() {
        return new InMemoryKnowledgePointRepository();
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public ProjectCaseRepository jdbcProjectCaseRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcProjectCaseRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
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

    /** 知识点 ↔ 技能标签对齐（AC-18）：依据真实采集到的技能证据，未命中保持 UNMAPPED。 */
    @Bean
    public KnowledgePointMappingService knowledgePointMappingService(
            KnowledgePointRepository points, SkillTagRepository tags, SkillEvidenceRepository evidence) {
        return new KnowledgePointMappingService(points, tags, evidence);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public CourseUpdateRepository jdbcCourseUpdateRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcCourseUpdateRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public CourseUpdateRepository courseUpdateRepository() {
        return new InMemoryCourseUpdateRepository();
    }

    @Bean
    public CourseUpdateService courseUpdateService(CourseRepository courses, CourseUpdateRepository updates) {
        return new CourseUpdateService(courses, updates);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public AdjustmentRepository jdbcAdjustmentRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcAdjustmentRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public AdjustmentRepository adjustmentRepository() {
        return new InMemoryAdjustmentRepository();
    }

    @Bean
    public AdjustmentService adjustmentService(AdjustmentRepository repo) {
        return new AdjustmentService(repo);
    }

    /** 调整建议派生：从真实采集技能与知识点覆盖情况按确定性规则生成（INV-11 可追溯）。 */
    @Bean
    public AdjustmentDerivationService adjustmentDerivationService(
            org.springframework.beans.factory.ObjectProvider<JdbcTemplate> jdbcProvider,
            AdjustmentRepository repo) {
        return new AdjustmentDerivationService(jdbcProvider.getIfAvailable(), repo);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public ReportRepository jdbcAnnualReportRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcAnnualReportRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public ReportRepository reportRepository() {
        return new InMemoryReportRepository();
    }

    @Bean
    public AnnualReportService annualReportService(AdjustmentService adjustmentService, ReportRepository reports) {
        return new AnnualReportService(adjustmentService, reports);
    }
}
