package com.njivt.talent.curriculum.service;

import com.njivt.talent.curriculum.domain.Course;
import com.njivt.talent.curriculum.domain.CourseUpdate;
import com.njivt.talent.curriculum.repository.CourseRepository;
import com.njivt.talent.curriculum.repository.CourseUpdateRepository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * M4 课程更新建议服务（T-039/T-040 / REQ-14 / INV-10）。
 * 教师提交为 PENDING，未审批不生效；专业负责人 APPROVED 后建议内容应用于课程；REJECTED 不生效。
 * 失败显式：课程/建议不存在、重复审批均抛异常，不臆造结果。
 */
public class CourseUpdateService {

    private final CourseRepository courses;
    private final CourseUpdateRepository updates;

    public CourseUpdateService(CourseRepository courses, CourseUpdateRepository updates) {
        this.courses = courses;
        this.updates = updates;
    }

    /** T-039：教师提交建议（仅置 PENDING，不改课程）。 */
    public CourseUpdate submit(Long courseId, Long proposerId, String proposal) {
        Course course = findCourse(courseId);
        CourseUpdate u = new CourseUpdate();
        u.setCourseId(courseId);
        u.setProposerId(proposerId);
        u.setProposal(proposal);
        u.setStatus("PENDING");
        u.setCreatedAt(LocalDateTime.now());
        return updates.save(u);
    }

    /** T-040：专业负责人审批通过，更新生效。 */
    public CourseUpdate approve(Long updateId, Long approverId) {
        CourseUpdate u = requirePending(updateId);
        u.setStatus("APPROVED");
        u.setApproverId(approverId);
        u.setApprovedAt(LocalDateTime.now());
        updates.save(u);

        Course course = findCourse(u.getCourseId());
        course.setDescription(u.getProposal());
        return u;
    }

    /** T-040：拒绝建议，不生效。 */
    public CourseUpdate reject(Long updateId, Long approverId) {
        CourseUpdate u = requirePending(updateId);
        u.setStatus("REJECTED");
        u.setApproverId(approverId);
        u.setApprovedAt(LocalDateTime.now());
        return updates.save(u);
    }

    public List<CourseUpdate> list() {
        return updates.findAll();
    }

    private CourseUpdate requirePending(Long updateId) {
        CourseUpdate u = updates.findById(updateId);
        if (u == null) {
            throw new IllegalArgumentException("课程更新建议不存在: " + updateId);
        }
        if (!"PENDING".equals(u.getStatus())) {
            throw new IllegalStateException("课程更新建议已处理，不可重复审批: " + updateId);
        }
        return u;
    }

    private Course findCourse(Long courseId) {
        return courses.findAll().stream()
                .filter(c -> c.getId().equals(courseId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("课程不存在: " + courseId));
    }
}
