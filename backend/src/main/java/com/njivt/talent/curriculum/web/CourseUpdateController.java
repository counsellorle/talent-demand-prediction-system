package com.njivt.talent.curriculum.web;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import com.njivt.talent.curriculum.domain.CourseUpdate;
import com.njivt.talent.curriculum.service.CourseUpdateService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * M4 课程更新建议 API（T-039/T-040 / REQ-14 / INV-10）。
 */
@RestController
@RequestMapping("/api/v1")
public class CourseUpdateController {

    private final CourseUpdateService service;

    public CourseUpdateController(CourseUpdateService service) {
        this.service = service;
    }

    /** T-039：教师提交更新建议（PENDING，未审批不生效）。 */
    @PostMapping("/course-updates")
    public ApiResponse<?> submit(@RequestBody SubmitRequest req) {
        try {
            CourseUpdate u = service.submit(req.getCourseId(), req.getProposerId(), req.getProposal());
            return ApiResponse.ok(u, TraceContext.get());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, e.getMessage());
        }
    }

    /** T-040：专业负责人审批通过，更新生效。 */
    @PostMapping("/course-updates/{id}/approve")
    public ApiResponse<?> approve(@PathVariable Long id, @RequestBody ApproveRequest req) {
        try {
            CourseUpdate u = service.approve(id, req.getApproverId());
            return ApiResponse.ok(u, TraceContext.get());
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, e.getMessage());
        }
    }

    /** 查询更新建议列表。 */
    @GetMapping("/course-updates")
    public ApiResponse<?> list() {
        return ApiResponse.ok(service.list(), TraceContext.get());
    }

    public static class SubmitRequest {
        private Long courseId;
        private Long proposerId;
        private String proposal;
        public Long getCourseId() { return courseId; }
        public void setCourseId(Long v) { this.courseId = v; }
        public Long getProposerId() { return proposerId; }
        public void setProposerId(Long v) { this.proposerId = v; }
        public String getProposal() { return proposal; }
        public void setProposal(String v) { this.proposal = v; }
    }

    public static class ApproveRequest {
        private Long approverId;
        public Long getApproverId() { return approverId; }
        public void setApproverId(Long v) { this.approverId = v; }
    }
}
