package com.njivt.talent.curriculum;

import com.njivt.talent.curriculum.domain.Adjustment;
import com.njivt.talent.curriculum.domain.AnnualReport;
import com.njivt.talent.curriculum.repository.AdjustmentRepository;
import com.njivt.talent.curriculum.repository.InMemoryAdjustmentRepository;
import com.njivt.talent.curriculum.repository.InMemoryReportRepository;
import com.njivt.talent.curriculum.repository.ReportRepository;
import com.njivt.talent.curriculum.service.AnnualReportService;
import com.njivt.talent.curriculum.service.AdjustmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-043 AC-22 年度报告触发与归档测试（先证后码）。
 * - 归档须保留来源链路（INV-11）
 * - 数据不足（建议不足4项）时不得伪造达标报告，显式暴露缺口
 */
class AnnualReportTest {

    private AdjustmentService adjustmentService;
    private ReportRepository reports;
    private AnnualReportService reportService;

    @BeforeEach
    void setUp() {
        AdjustmentRepository repo = new InMemoryAdjustmentRepository();
        adjustmentService = new AdjustmentService(repo);
        reports = new InMemoryReportRepository();
        reportService = new AnnualReportService(adjustmentService, reports);
    }

    @Test
    void AC_22_归档保留来源链路可追溯() {
        Adjustment a1 = adjustmentService.add(2026, "建议1",
                Arrays.asList("项目A"), Arrays.asList("公开招聘平台/岗位A", "招聘平台/岗位B"));
        adjustmentService.confirm(a1.getId(), 20L);
        Adjustment a2 = adjustmentService.add(2026, "建议2",
                Arrays.asList("项目B"), Arrays.asList("公开招聘平台/岗位C"));
        adjustmentService.confirm(a2.getId(), 20L);

        AnnualReport report = reportService.generate(2026);
        assertNotNull(report);
        assertEquals(2026, report.getYear());
        assertNotNull(report.getArchivedAt(), "归档时间须记录");
        assertFalse(report.getSourceRefs().isEmpty(), "报告须保留来源链路（INV-11/AC-22）");
        assertTrue(report.getSourceRefs().stream().anyMatch(s -> s.contains("公开招聘平台")),
                "来源链路须可追溯到具体数据来源");
        assertEquals(2, report.getAdviceCount());
        assertNotNull(reports.findById(report.getId()), "报告须落归档仓储");
    }

    @Test
    void AC_22_不足4项时报告显式标注缺口不伪造达标() {
        Adjustment a = adjustmentService.add(2026, "建议1",
                Arrays.asList("项目A"), Arrays.asList("公开招聘平台/岗位A"));
        adjustmentService.confirm(a.getId(), 20L);

        AnnualReport report = reportService.generate(2026);
        assertFalse(report.isQualified(), "不足 4 项不得标记为达标（AC-21）");
        assertNotNull(report.getGapMessage());
        assertTrue(report.getGapMessage().contains("缺口"), "缺口须在报告中显式暴露");
    }

    @Test
    void AC_22_无建议时报告不伪造() {
        AnnualReport report = reportService.generate(2026);
        assertEquals(0, report.getAdviceCount());
        assertFalse(report.isQualified());
        assertTrue(report.getGapMessage().contains("缺口"));
    }
}
