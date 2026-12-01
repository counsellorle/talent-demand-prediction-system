package com.njivt.talent.prediction;

import com.njivt.talent.prediction.domain.DemandSample;
import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.statistics.DeterministicStatistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-029 / AC-13：确定性统计计算（ADR-03，数值计算在后端 Java 实现，不依赖大模型）。
 * 趋势、排行、环比增长率均为确定性结果；数据不足时显式标注可信度限制。
 */
class DeterministicStatisticsTest {

    private DeterministicStatistics stats;

    @BeforeEach
    void setUp() {
        stats = new DeterministicStatistics();
    }

    private DemandSample sample(String period, String dimensionValue, int demand) {
        return new DemandSample(period, dimensionValue, demand, "公开招聘平台");
    }

    @Test
    void AC_13_按技能维度计算趋势与排行() {
        List<DemandSample> samples = Arrays.asList(
                sample("2026-01", "Java", 100),
                sample("2026-02", "Java", 130),
                sample("2026-01", "Python", 80),
                sample("2026-02", "Python", 70));

        DeterministicStatistics.AnalysisResult result =
                stats.analyze(DimensionType.SKILL, samples);

        assertEquals(DimensionType.SKILL, result.getDimensionType());
        assertNotNull(result.getTrend());
        assertEquals(2, result.getTrend().size(), "两个周期应有两点趋势");
        assertTrue(result.getTrend().get(0).getPeriod().compareTo(result.getTrend().get(1).getPeriod()) < 0,
                "趋势点须按周期升序");
        assertNotNull(result.getRanking());
        assertEquals("Java", result.getRanking().get(0).getItem(), "需求总量 Java 高于 Python");
        assertEquals(230, result.getRanking().get(0).getTotal(), "Java 总量=100+130");
    }

    @Test
    void AC_13_环比增长率确定性计算() {
        List<DemandSample> samples = Arrays.asList(
                sample("2026-01", "Java", 100),
                sample("2026-02", "Java", 130));
        DeterministicStatistics.AnalysisResult result = stats.analyze(DimensionType.SKILL, samples);
        // 130/100 - 1 = 0.30
        assertEquals(0.30, result.getTrend().get(1).getMomGrowth(), 0.0001);
    }

    @Test
    void AC_13_数据不足时标注低可信度不冒充趋势() {
        List<DemandSample> samples = Collections.singletonList(sample("2026-01", "Java", 10));
        DeterministicStatistics.AnalysisResult result = stats.analyze(DimensionType.SKILL, samples);
        assertEquals(DeterministicStatistics.Confidence.LOW, result.getConfidence());
        assertFalse(result.getLimitations().isEmpty(), "须显式给出可信度限制");
    }

    @Test
    void AC_13_空数据返回低可信度而非臆造() {
        DeterministicStatistics.AnalysisResult result =
                stats.analyze(DimensionType.REGION, Collections.<DemandSample>emptyList());
        assertEquals(DeterministicStatistics.Confidence.LOW, result.getConfidence());
        assertTrue(result.getTrend().isEmpty());
        assertTrue(result.getRanking().isEmpty());
    }

    @Test
    void AC_13_不同维度分别统计() {
        List<DemandSample> samples = Arrays.asList(
                new DemandSample("2026-01", "江苏", 50, "公开统计"),
                new DemandSample("2026-02", "江苏", 60, "公开统计"),
                new DemandSample("2026-02", "浙江", 40, "公开统计"));
        DeterministicStatistics.AnalysisResult result = stats.analyze(DimensionType.REGION, samples);
        assertEquals(DimensionType.REGION, result.getDimensionType());
        assertEquals(2, result.getTrend().size());
        assertEquals("江苏", result.getRanking().get(0).getItem());
    }
}
