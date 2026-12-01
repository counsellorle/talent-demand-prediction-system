package com.njivt.talent.curriculum.web;

import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import com.njivt.talent.curriculum.service.CurriculumService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * M4 课程资源 API（T-037/T-038 / REQ-12~14 / AC-17~19）。
 * 控制器仅解析请求、调用服务、包装响应，不写业务逻辑。
 */
@RestController
@RequestMapping("/api/v1")
public class CurriculumController {

    private final CurriculumService service;

    public CurriculumController(CurriculumService service) {
        this.service = service;
    }

    /** T-037/AC-17：课程体系列表。 */
    @GetMapping("/courses")
    public ApiResponse<?> courses() {
        return ApiResponse.ok(service.listCourses(), TraceContext.get());
    }

    /** T-037/AC-18：知识技能点列表（映射状态显式）。 */
    @GetMapping("/knowledge-points")
    public ApiResponse<?> knowledgePoints() {
        return ApiResponse.ok(service.listKnowledgePoints(), TraceContext.get());
    }

    /** T-038/AC-19：项目案例与环节覆盖情况（缺环节显式）。 */
    @GetMapping("/project-cases")
    public ApiResponse<?> projectCases() {
        return ApiResponse.ok(service.projectCaseCoverage(), TraceContext.get());
    }

    /** 交付检查：AC-17/18/19 一次判定，缺口显式。 */
    @GetMapping("/curriculum/delivery-check")
    public ApiResponse<?> deliveryCheck() {
        return ApiResponse.ok(service.deliveryCheck(), TraceContext.get());
    }
}
