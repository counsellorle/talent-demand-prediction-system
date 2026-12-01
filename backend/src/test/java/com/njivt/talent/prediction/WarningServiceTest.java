package com.njivt.talent.prediction;

import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.domain.WarningResult;
import com.njivt.talent.prediction.service.WarningService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-032 / AC-15（先写失败测试）：数据不完整或未配置阈值时不出具预警，并显式提示原因。
 * OPEN-07 已确认：阈值可配置、调整留痕；未配置即不出预警。
 */
class WarningServiceTest {

    private WarningService warningService;

    @BeforeEach
    void setUp() {
        warningService = new WarningService();
    }

    @Test
    void AC_15_未配置阈值时不出预警且显式提示() {
        List<WarningService.WarningCandidate> candidates = Arrays.asList(
                new WarningService.WarningCandidate("Java", 0.5, "公开招聘平台#2026-02"));
        WarningResult result = warningService.evaluate(DimensionType.SKILL, candidates);
        assertTrue(result.getWarnings().isEmpty(), "未配置阈值不得输出预警");
        assertFalse(result.getReason().contains("null"), "提示须具体");
        assertTrue(result.getReason().contains("阈值") || result.getReason().contains("配置"),
                "须显式提示阈值未配置: " + result.getReason());
    }

    @Test
    void AC_15_数据不完整的技能项被跳过不估算() {
        warningService.setThreshold(0.30);
        List<WarningService.WarningCandidate> candidates = Arrays.asList(
                new WarningService.WarningCandidate("Java", 0.50, "公开招聘平台#2026-02"),
                new WarningService.WarningCandidate("Python", null, "数据缺失"));
        WarningResult result = warningService.evaluate(DimensionType.SKILL, candidates);
        assertEquals(1, result.getWarnings().size(), "仅完整数据项出预警");
        assertEquals("Java", result.getWarnings().get(0).getItem());
        assertEquals(1, result.getSkipped().size(), "不完整项须跳过并标注原因");
        assertEquals("Python", result.getSkipped().get(0).getItem());
    }

    @Test
    void AC_15_已配置阈值且数据完整时按阈值判定预警() {
        warningService.setThreshold(0.30);
        List<WarningService.WarningCandidate> candidates = Arrays.asList(
                new WarningService.WarningCandidate("Java", 0.50, "公开招聘平台#2026-02"),
                new WarningService.WarningCandidate("Python", 0.10, "公开招聘平台#2026-02"));
        WarningResult result = warningService.evaluate(DimensionType.SKILL, candidates);
        assertEquals(1, result.getWarnings().size(), "仅超阈值项预警");
        assertEquals("Java", result.getWarnings().get(0).getItem());
        assertNotNull(result.getWarnings().get(0).getBasis(), "预警须可追溯(INV-11)");
        assertTrue(result.getWarnings().get(0).getBasis().contains("公开招聘平台"), "依据须含来源");
    }

    @Test
    void AC_15_阈值调整留痕可查询() {
        warningService.setThreshold(0.30);
        warningService.setThreshold(0.50);
        List<WarningService.ThresholdChange> changes = warningService.getChangeHistory();
        assertEquals(2, changes.size(), "阈值调整须留痕(OPEN-07)");
        assertEquals(0.30, changes.get(0).getNewValue(), 0.0001);
        assertEquals(0.50, changes.get(1).getNewValue(), 0.0001);
    }

    @Test
    void AC_15_空候选数据不出预警() {
        warningService.setThreshold(0.30);
        WarningResult result = warningService.evaluate(DimensionType.TIME, Collections.<WarningService.WarningCandidate>emptyList());
        assertTrue(result.getWarnings().isEmpty());
    }
}
