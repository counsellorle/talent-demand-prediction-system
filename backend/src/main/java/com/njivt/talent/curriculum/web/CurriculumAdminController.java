package com.njivt.talent.curriculum.web;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import com.njivt.talent.curriculum.domain.Course;
import com.njivt.talent.curriculum.domain.KnowledgePoint;
import com.njivt.talent.curriculum.service.CurriculumService;
import com.njivt.talent.curriculum.service.KnowledgePointMappingService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程体系维护 API（M7+ / REQ-12/13）。
 * 原 T-037 只有 GET 端点，课程只能靠数据库迁移预置，页面无法扩充——这里补上写入口。
 * 对齐端点（POST /curriculum/knowledge-points/map）把知识点与真实采集到的技能标签关联，
 * 未命中仍显式保留 UNMAPPED（AC-18），不伪造映射。
 */
@RestController
@RequestMapping("/api/v1")
public class CurriculumAdminController {

    private final CurriculumService service;
    private final KnowledgePointMappingService mappingService;
    private final com.njivt.talent.ai.tag.service.SkillTagAggregationService tagAggregation;

    public CurriculumAdminController(CurriculumService service, KnowledgePointMappingService mappingService,
                                     com.njivt.talent.ai.tag.service.SkillTagAggregationService tagAggregation) {
        this.service = service;
        this.mappingService = mappingService;
        this.tagAggregation = tagAggregation;
    }

    /** 新增课程。 */
    @PostMapping("/courses")
    public ApiResponse<?> createCourse(@RequestBody CreateCourseRequest req) {
        try {
            Course course = service.createCourse(req.getCourseName(), req.getCourseType(), req.getDescription());
            return ApiResponse.ok(course, TraceContext.get());
        } catch (BusinessException e) {
            return ApiResponse.fail(e.getErrorCode().getCode(), e.getMessage(), TraceContext.get());
        }
    }

    /** 新增知识技能点（新建即 UNMAPPED，等待与技能分析结果对齐）。 */
    @PostMapping("/knowledge-points")
    public ApiResponse<?> createKnowledgePoint(@RequestBody CreateKnowledgePointRequest req) {
        try {
            KnowledgePoint point = service.createKnowledgePoint(req.getPointName(), req.getCourseId());
            return ApiResponse.ok(point, TraceContext.get());
        } catch (BusinessException e) {
            return ApiResponse.fail(e.getErrorCode().getCode(), e.getMessage(), TraceContext.get());
        }
    }

    /** 与技能分析结果对齐：先把采集到的技能聚合成标签，再按别名/同名/包含规则回填映射。 */
    @PostMapping("/curriculum/knowledge-points/map")
    public ApiResponse<?> mapKnowledgePoints() {
        int newTags = tagAggregation.aggregate();
        KnowledgePointMappingService.MappingReport report = mappingService.apply();
        report.setNewTags(newTags);
        return ApiResponse.ok(report, TraceContext.get());
    }

    public static class CreateCourseRequest {
        private String courseName;
        private String courseType;
        private String description;
        public String getCourseName() { return courseName; }
        public void setCourseName(String v) { this.courseName = v; }
        public String getCourseType() { return courseType; }
        public void setCourseType(String v) { this.courseType = v; }
        public String getDescription() { return description; }
        public void setDescription(String v) { this.description = v; }
    }

    public static class CreateKnowledgePointRequest {
        private String pointName;
        private Long courseId;
        public String getPointName() { return pointName; }
        public void setPointName(String v) { this.pointName = v; }
        public Long getCourseId() { return courseId; }
        public void setCourseId(Long v) { this.courseId = v; }
    }
}
