package com.njivt.talent.curriculum.service;

import com.njivt.talent.curriculum.domain.Course;
import com.njivt.talent.curriculum.domain.KnowledgePoint;
import com.njivt.talent.curriculum.domain.ProjectCase;
import com.njivt.talent.curriculum.repository.CourseRepository;
import com.njivt.talent.curriculum.repository.KnowledgePointRepository;
import com.njivt.talent.curriculum.repository.ProjectCaseRepository;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * M4 课程资源领域服务（T-037/T-038 / REQ-12~14 / AC-17~19）。
 * - AC-17/INV-05：课程体系至少 1 套 ACTIVE（ARCHIVED 不充数）
 * - AC-18：知识技能点与技能标签分析衔接；映射缺失显式标记 UNMAPPED，不以空映射冒充
 * - AC-19：项目案例覆盖软件工程全环节；缺环节显式列出
 * 技能标签存在性通过 Predicate 门面注入（ADR-02 模块内 Bean 调用），无物理外键。
 */
public class CurriculumService {

    /** 软件工程全环节（AC-19 覆盖判定口径）。 */
    public static final List<String> REQUIRED_PHASES =
            Collections.unmodifiableList(Arrays.asList("需求", "设计", "编码", "测试", "部署", "运维"));

    private final CourseRepository courses;
    private final KnowledgePointRepository points;
    private final ProjectCaseRepository cases;
    /** 技能标签存在性判定：由装配层接入 skill_tag 仓储（ADR-02）。 */
    private final Predicate<Long> tagExists;

    public CurriculumService(CourseRepository courses, KnowledgePointRepository points,
                             ProjectCaseRepository cases, Predicate<Long> tagExists) {
        this.courses = courses;
        this.points = points;
        this.cases = cases;
        this.tagExists = tagExists;
    }

    /** T-037：课程体系列表。 */
    public List<Course> listCourses() {
        return courses.findAll();
    }

    /**
     * 新增课程（页面维护入口）。
     * 课程名在同一体系内唯一，重名直接拒绝而不是静默改写已有课程。
     */
    public Course createCourse(String courseName, String courseType, String description) {
        String name = courseName == null ? "" : courseName.trim();
        if (name.isEmpty()) {
            throw new com.njivt.talent.common.exception.BusinessException(
                    com.njivt.talent.common.exception.ErrorCode.VALIDATION_ERROR, "课程名称不能为空");
        }
        for (Course existing : courses.findAll()) {
            if (name.equals(existing.getCourseName())) {
                throw new com.njivt.talent.common.exception.BusinessException(
                        com.njivt.talent.common.exception.ErrorCode.VALIDATION_ERROR,
                        "课程已存在：" + name);
            }
        }
        Course course = new Course();
        course.setCourseName(name);
        course.setCourseType(courseType == null || courseType.trim().isEmpty() ? "专业核心课" : courseType.trim());
        course.setDescription(description);
        course.setStatus("ACTIVE");
        courses.save(course);
        return course;
    }

    /**
     * 新增知识技能点。新建即 UNMAPPED（AC-18：不预设映射，须由技能分析结果回填）。
     */
    public KnowledgePoint createKnowledgePoint(String pointName, Long courseId) {
        String name = pointName == null ? "" : pointName.trim();
        if (name.isEmpty() || courseId == null) {
            throw new com.njivt.talent.common.exception.BusinessException(
                    com.njivt.talent.common.exception.ErrorCode.VALIDATION_ERROR,
                    "知识点名称与所属课程均为必填");
        }
        boolean courseExists = false;
        for (Course c : courses.findAll()) {
            if (courseId.equals(c.getId())) {
                courseExists = true;
                break;
            }
        }
        if (!courseExists) {
            throw new com.njivt.talent.common.exception.BusinessException(
                    com.njivt.talent.common.exception.ErrorCode.NOT_FOUND, "课程不存在: " + courseId);
        }
        for (KnowledgePoint existing : points.findAll()) {
            if (name.equals(existing.getPointName()) && courseId.equals(existing.getCourseId())) {
                throw new com.njivt.talent.common.exception.BusinessException(
                        com.njivt.talent.common.exception.ErrorCode.VALIDATION_ERROR,
                        "该课程下已存在同名知识点：" + name);
            }
        }
        KnowledgePoint point = new KnowledgePoint();
        point.setPointName(name);
        point.setCourseId(courseId);
        point.setTagId(null);
        point.setMappingStatus("UNMAPPED");
        point.setMappingNote("新建知识点，尚未与技能分析结果对齐");
        points.save(point);
        return point;
    }

    /** T-037/AC-18：知识技能点列表，映射状态按技能标签库实时判定（不以空映射冒充）。 */
    public List<KnowledgePointView> listKnowledgePoints() {
        List<KnowledgePointView> views = new ArrayList<>();
        for (KnowledgePoint p : points.findAll()) {
            boolean mapped = p.getTagId() != null && tagExists.test(p.getTagId());
            String status = mapped ? "MAPPED" : "UNMAPPED";
            String note;
            if (mapped) {
                note = p.getMappingNote() == null || p.getMappingNote().trim().isEmpty()
                        ? "已关联技能标签 #" + p.getTagId() : p.getMappingNote();
            } else {
                note = p.getMappingNote() == null || p.getMappingNote().trim().isEmpty()
                        ? "技能标签不存在或未关联，无法与技能分析结果衔接" : p.getMappingNote();
            }
            views.add(new KnowledgePointView(p.getId(), p.getPointName(), p.getCourseId(),
                    p.getTagId(), status, note));
        }
        return views;
    }

    /** T-038/AC-19：项目案例与覆盖情况。 */
    public ProjectCaseCoverage projectCaseCoverage() {
        List<ProjectCase> all = cases.findAll();
        Set<String> covered = new LinkedHashSet<>();
        for (ProjectCase pc : all) {
            if (pc.getPhase() != null && REQUIRED_PHASES.contains(pc.getPhase())) {
                covered.add(pc.getPhase());
            }
        }
        List<String> missing = new ArrayList<>();
        for (String phase : REQUIRED_PHASES) {
            if (!covered.contains(phase)) {
                missing.add(phase);
            }
        }
        return new ProjectCaseCoverage(all, new ArrayList<>(covered), missing, missing.isEmpty());
    }

    /** T-037/T-038 交付检查：AC-17/18/19 三项一次判定，缺口显式列出。 */
    public DeliveryCheck deliveryCheck() {
        List<String> issues = new ArrayList<>();

        boolean hasActiveCourse = false;
        for (Course c : courses.findAll()) {
            if ("ACTIVE".equals(c.getStatus())) {
                hasActiveCourse = true;
                break;
            }
        }
        if (!hasActiveCourse) {
            issues.add("课程体系未建成：需至少 1 套 ACTIVE 课程（INV-05/AC-17）");
        }

        int unmapped = 0;
        for (KnowledgePointView v : listKnowledgePoints()) {
            if ("UNMAPPED".equals(v.getMappingStatus())) {
                unmapped++;
            }
        }
        if (unmapped > 0) {
            issues.add("知识技能点映射缺失 " + unmapped + " 项，未与技能分析结果衔接（AC-18）");
        }

        ProjectCaseCoverage coverage = projectCaseCoverage();
        if (!coverage.isFullCoverage()) {
            issues.add("项目案例未覆盖全环节，缺失：" + String.join("、", coverage.getMissingPhases())
                    + "（AC-19）");
        }

        return new DeliveryCheck(issues.isEmpty(), issues);
    }

    /** 知识技能点视图（映射状态显式）。 */
    public static class KnowledgePointView {
        private final Long id;
        private final String pointName;
        private final Long courseId;
        private final Long tagId;
        private final String mappingStatus;
        private final String mappingNote;

        public KnowledgePointView(Long id, String pointName, Long courseId, Long tagId,
                                  String mappingStatus, String mappingNote) {
            this.id = id;
            this.pointName = pointName;
            this.courseId = courseId;
            this.tagId = tagId;
            this.mappingStatus = mappingStatus;
            this.mappingNote = mappingNote;
        }

        public Long getId() { return id; }
        public String getPointName() { return pointName; }
        public Long getCourseId() { return courseId; }
        public Long getTagId() { return tagId; }
        public String getMappingStatus() { return mappingStatus; }
        public String getMappingNote() { return mappingNote; }
    }

    /** 项目案例覆盖视图。 */
    public static class ProjectCaseCoverage {
        private final List<ProjectCase> cases;
        private final List<String> coveredPhases;
        private final List<String> missingPhases;
        private final boolean fullCoverage;

        public ProjectCaseCoverage(List<ProjectCase> cases, List<String> coveredPhases,
                                   List<String> missingPhases, boolean fullCoverage) {
            this.cases = cases;
            this.coveredPhases = coveredPhases;
            this.missingPhases = missingPhases;
            this.fullCoverage = fullCoverage;
        }

        public List<ProjectCase> getCases() { return cases; }
        public List<String> getCoveredPhases() { return coveredPhases; }
        public List<String> getMissingPhases() { return missingPhases; }
        public boolean isFullCoverage() { return fullCoverage; }
    }

    /** 交付检查视图（缺口显式）。 */
    public static class DeliveryCheck {
        private final boolean passed;
        private final List<String> issues;

        public DeliveryCheck(boolean passed, List<String> issues) {
            this.passed = passed;
            this.issues = issues;
        }

        public boolean isPassed() { return passed; }
        public List<String> getIssues() { return issues; }
    }
}
