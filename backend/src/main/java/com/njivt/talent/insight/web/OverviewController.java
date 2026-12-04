package com.njivt.talent.insight.web;

import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import com.njivt.talent.insight.service.OverviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 产业数据库概览与岗位需求洞察 API（原型"产业数据库概览""岗位需求与技能分析"）。
 * 与预测接口的分工：本接口输出"已发生的统计事实"，预测接口输出"外推趋势"，两者不混用。
 */
@RestController
@RequestMapping("/api/v1/overview")
public class OverviewController {

    private final OverviewService service;

    public OverviewController(OverviewService service) {
        this.service = service;
    }

    /** 概览：总量、月度趋势、技能/城市/学历分布、薪资分位、来源渠道、最近导入批次。 */
    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary(
            @RequestParam(name = "months", defaultValue = "12") int months) {
        return ApiResponse.ok(service.summary(months), TraceContext.get());
    }

    /** 岗位需求与技能分析：按城市/学历/岗位关键词过滤后的统计与明细。 */
    @GetMapping("/demand")
    public ApiResponse<Map<String, Object>> demand(
            @RequestParam(name = "city", required = false) String city,
            @RequestParam(name = "education", required = false) String education,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "limit", defaultValue = "50") int limit) {
        return ApiResponse.ok(service.demand(city, education, keyword, limit), TraceContext.get());
    }

    /** 筛选器候选项：城市与学历取真实出现过的值，避免前端硬编码枚举。 */
    @GetMapping("/filters")
    public ApiResponse<Map<String, Object>> filters() {
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("cities", service.cityOptions());
        data.put("educations", service.educationOptions());
        return ApiResponse.ok(data, TraceContext.get());
    }
}
