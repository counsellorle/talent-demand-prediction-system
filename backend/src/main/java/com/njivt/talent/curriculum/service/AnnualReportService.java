package com.njivt.talent.curriculum.service;

import com.njivt.talent.curriculum.domain.Adjustment;
import com.njivt.talent.curriculum.domain.AnnualReport;
import com.njivt.talent.curriculum.repository.ReportRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * M4 年度报告触发与归档（T-043 / REQ-15/16 / AC-20/22 / ADR-07 / INV-11）。
 * 归档保留来源链路；数据不足时显式标注缺口，不伪造达标报告。
 * 采用薄领域层：年度触发由调度适配层（XXL-Job / 未来 M5）调用 generate，领域规则一致。
 */
public class AnnualReportService {

    private final AdjustmentService adjustmentService;
    private final ReportRepository reports;

    public AnnualReportService(AdjustmentService adjustmentService, ReportRepository reports) {
        this.adjustmentService = adjustmentService;
        this.reports = reports;
    }

    /** 触发年度调整报告归档（来源链路可追溯，缺口显式）。 */
    public AnnualReport generate(int year) {
        AdjustmentService.AnnualCheck check = adjustmentService.annualCheck(year);
        List<Adjustment> confirmed = new ArrayList<>();
        for (Adjustment a : adjustmentService.listByYear(year)) {
            if ("CONFIRMED".equals(a.getStatus())) {
                confirmed.add(a);
            }
        }

        // 来源链路：汇总所有已确认建议的 source_refs，去重保序（INV-11/AC-22）
        Set<String> refs = new LinkedHashSet<>();
        for (Adjustment a : confirmed) {
            if (a.getSourceRefs() != null) {
                refs.addAll(a.getSourceRefs());
            }
        }

        AnnualReport report = new AnnualReport();
        report.setYear(year);
        report.setAdviceCount(check.getConfirmedCount());
        report.setQualified(check.isPassed());
        report.setGapMessage(check.isPassed() ? null : check.getMessage());
        report.setSourceRefs(new ArrayList<>(refs));
        report.setArchivedAt(LocalDateTime.now());
        return reports.save(report);
    }

    public AnnualReport findById(Long id) {
        AnnualReport r = reports.findById(id);
        if (r == null) {
            throw new IllegalArgumentException("报告不存在: " + id);
        }
        return r;
    }
}
