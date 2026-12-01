package com.njivt.talent.curriculum;

import com.njivt.talent.curriculum.domain.Adjustment;
import com.njivt.talent.curriculum.repository.AdjustmentRepository;
import com.njivt.talent.curriculum.repository.InMemoryAdjustmentRepository;
import com.njivt.talent.curriculum.service.AdjustmentService;
import com.njivt.talent.curriculum.service.AdjustmentService.AnnualCheck;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-041/T-042 INV-04 / AC-20/21 年度调整建议测试（先证后码）。
 * T-042 重点：不足 4 项时显式暴露缺口，不视为达标（先写失败测试）。
 */
class AdjustmentTest {

    private AdjustmentRepository repo;
    private AdjustmentService service;

    @BeforeEach
    void setUp() {
        repo = new InMemoryAdjustmentRepository();
        service = new AdjustmentService(repo);
    }

    private void addConfirmed(int year, String suggestion) {
        Adjustment a = service.add(year, suggestion,
                Arrays.asList("项目-" + suggestion), Arrays.asList("公开招聘平台"));
        service.confirm(a.getId(), 20L);
    }

    @Test
    void AC_20_年度不少于4项建议及清单视为达标() {
        for (int i = 1; i <= 4; i++) {
            addConfirmed(2026, "建议" + i);
        }
        AnnualCheck check = service.annualCheck(2026);
        assertEquals(4, check.getConfirmedCount());
        assertEquals(0, check.getGap());
        assertTrue(check.isPassed(), "4 项已确认建议应达标（INV-04/AC-20）");
        assertTrue(check.getMessage().contains("达标"));
    }

    @Test
    void AC_21_不足4项时显式暴露缺口不视为达标() {
        addConfirmed(2026, "建议1");
        addConfirmed(2026, "建议2");

        AnnualCheck check = service.annualCheck(2026);
        assertEquals(2, check.getConfirmedCount());
        assertEquals(2, check.getGap(), "缺口数 = 4 - 已确认数，必须显式给出");
        assertFalse(check.isPassed(), "不足 4 项不得视为达标（AC-21）");
        assertNotNull(check.getMessage());
        assertTrue(check.getMessage().contains("缺口"), "缺口须在消息中显式暴露");
        assertTrue(check.getMessage().contains("2"), "缺口数量须在消息中体现");
    }

    @Test
    void AC_21_零建议时缺口为4且显式暴露() {
        AnnualCheck check = service.annualCheck(2026);
        assertEquals(0, check.getConfirmedCount());
        assertEquals(4, check.getGap());
        assertFalse(check.isPassed());
        assertTrue(check.getMessage().contains("缺口"));
    }

    @Test
    void AC_21_DRAFT状态不计入已确认数量() {
        service.add(2026, "草稿建议1", Collections.singletonList("项目"), Collections.singletonList("来源"));
        service.add(2026, "草稿建议2", Collections.singletonList("项目"), Collections.singletonList("来源"));
        addConfirmed(2026, "已确认建议");

        AnnualCheck check = service.annualCheck(2026);
        assertEquals(1, check.getConfirmedCount(), "DRAFT 不计入已确认数量");
        assertEquals(3, check.getGap());
        assertFalse(check.isPassed());
    }

    @Test
    void AC_20_按年度分别统计() {
        addConfirmed(2025, "去年建议1");
        addConfirmed(2026, "今年建议1");
        assertEquals(3, service.annualCheck(2025).getGap(), "2025 仅 1 项，缺口 3");
        assertEquals(3, service.annualCheck(2026).getGap(), "2026 仅 1 项，缺口 3");
    }

    @Test
    void AC_20_确认建议须显式失败于不存在项() {
        assertThrows(IllegalArgumentException.class, () -> service.confirm(999L, 20L),
                "确认不存在的建议须显式失败");
    }
}
