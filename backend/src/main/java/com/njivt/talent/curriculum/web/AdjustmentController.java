package com.njivt.talent.curriculum.web;

import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import com.njivt.talent.curriculum.domain.Adjustment;
import com.njivt.talent.curriculum.domain.AnnualReport;
import com.njivt.talent.curriculum.service.AdjustmentDerivationService;
import com.njivt.talent.curriculum.service.AdjustmentService;
import com.njivt.talent.curriculum.service.AnnualReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * M4 年度调整建议与报告 API（T-041/T-042/T-043 / REQ-15/16 / AC-20/21/22）。
 */
@RestController
@RequestMapping("/api/v1")
public class AdjustmentController {

    private final AdjustmentService adjustmentService;
    private final AnnualReportService reportService;
    /** 派生服务仅在 jdbc 模式可用；测试可只注入前两者（derivation 为 null 时接口显式报错）。 */
    private final AdjustmentDerivationService derivation;

    public AdjustmentController(AdjustmentService adjustmentService, AnnualReportService reportService) {
        this(adjustmentService, reportService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AdjustmentController(AdjustmentService adjustmentService, AnnualReportService reportService,
                                AdjustmentDerivationService derivation) {
        this.adjustmentService = adjustmentService;
        this.reportService = reportService;
        this.derivation = derivation;
    }

    /**
     * 从真实采集数据派生年度调整建议（ADD/MODIFY + 优先级 + 数据依据）。
     * 幂等：同年度同文本建议跳过；派生结果仍为 DRAFT，需专业负责人确认才计入达标（AC-20）。
     */
    @PostMapping("/adjustments/derive")
    public ApiResponse<?> derive(@RequestParam(required = false) Integer year,
                                 @RequestParam(required = false) String targetMajor) {
        if (derivation == null) {
            return ApiResponse.fail("E400",
                    "当前装配下不可用派生能力（需 APP_PERSISTENCE=jdbc 且有已入库采集数据）",
                    TraceContext.get());
        }
        int y = year == null ? java.time.Year.now().getValue() + 1 : year;
        try {
            return ApiResponse.ok(derivation.derive(y, targetMajor), TraceContext.get());
        } catch (com.njivt.talent.common.exception.BusinessException e) {
            return ApiResponse.fail(e.getErrorCode().getCode(), e.getMessage(), TraceContext.get());
        }
    }

    /** T-041/AC-20：查询年度调整建议。year 缺省取当前自然年，避免直接 500。 */
    @GetMapping("/adjustments")
    public ApiResponse<?> list(@RequestParam(required = false) Integer year) {
        int y = year == null ? java.time.Year.now().getValue() : year;
        return ApiResponse.ok(adjustmentService.listByYear(y), TraceContext.get());
    }

    /**
     * T-041：专业负责人确认建议。
     * 确认人取令牌 sub（JwtAuthFilter 注入的可信身份），请求体 id 仅在无令牌环境（联调）下兜底；
     * 避免前端传一个编造的数值 id 造成"谁确认的"不可追溯。
     */
    @PostMapping("/adjustments/{id}/confirm")
    public ApiResponse<?> confirm(@PathVariable Long id,
                                  @RequestBody(required = false) ConfirmRequest req,
                                  javax.servlet.http.HttpServletRequest request) {
        try {
            Object subject = request.getAttribute(com.njivt.talent.auth.JwtAuthFilter.SUBJECT_ATTRIBUTE);
            String actor = subject instanceof String ? (String) subject
                    : (req == null ? null : req.getConfirmerName());
            Adjustment a = adjustmentService.confirm(id, req == null ? null : req.getConfirmerId(), actor);
            return ApiResponse.ok(a, TraceContext.get());
        } catch (IllegalArgumentException e) {
            return ApiResponse.fail("E400", e.getMessage(), TraceContext.get());
        }
    }

    /** T-042/AC-21：年度交付检查，显式暴露缺口。year 缺省取当前自然年。 */
    @GetMapping("/adjustments/annual-check")
    public ApiResponse<?> annualCheck(@RequestParam(required = false) Integer year) {
        int y = year == null ? java.time.Year.now().getValue() : year;
        return ApiResponse.ok(adjustmentService.annualCheck(y), TraceContext.get());
    }

    /** T-041：编制调整建议（草案）。 */
    @PostMapping("/adjustments")
    public ApiResponse<?> add(@RequestBody AddRequest req) {
        Adjustment a = adjustmentService.add(req.getYear(), req.getSuggestion(),
                req.getProjectList(), req.getSourceRefs());
        return ApiResponse.ok(a, TraceContext.get());
    }

    /** T-043/AC-22：触发年度报告归档。 */
    @PostMapping("/reports/annual/generate")
    public ApiResponse<AnnualReport> generateReport(@RequestBody YearRequest req) {
        return ApiResponse.ok(reportService.generate(req.getYear()), TraceContext.get());
    }

    /** 查询归档报告。 */
    @GetMapping("/reports/annual/{id}")
    public ApiResponse<AnnualReport> getReport(@PathVariable Long id) {
        try {
            return ApiResponse.ok(reportService.findById(id), TraceContext.get());
        } catch (IllegalArgumentException e) {
            return ApiResponse.fail("E404", e.getMessage(), TraceContext.get());
        }
    }

    public static class ConfirmRequest {
        private Long confirmerId;
        private String confirmerName;
        public Long getConfirmerId() { return confirmerId; }
        public void setConfirmerId(Long v) { this.confirmerId = v; }
        public String getConfirmerName() { return confirmerName; }
        public void setConfirmerName(String v) { this.confirmerName = v; }
    }

    public static class YearRequest {
        private int year;
        public int getYear() { return year; }
        public void setYear(int v) { this.year = v; }
    }

    public static class AddRequest {
        private int year;
        private String suggestion;
        private java.util.List<String> projectList;
        private java.util.List<String> sourceRefs;
        public int getYear() { return year; }
        public void setYear(int v) { this.year = v; }
        public String getSuggestion() { return suggestion; }
        public void setSuggestion(String v) { this.suggestion = v; }
        public java.util.List<String> getProjectList() { return projectList; }
        public void setProjectList(java.util.List<String> v) { this.projectList = v; }
        public java.util.List<String> getSourceRefs() { return sourceRefs; }
        public void setSourceRefs(java.util.List<String> v) { this.sourceRefs = v; }
    }
}
