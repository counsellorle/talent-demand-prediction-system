package com.njivt.talent.governance;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.governance.domain.QualityIssue;
import com.njivt.talent.governance.domain.QualityResult;
import com.njivt.talent.governance.repository.InMemoryQualityRepository;
import com.njivt.talent.governance.repository.QualityRepository;
import com.njivt.talent.governance.service.QualityGateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-017/T-018 质量门禁测试（先证后码）。
 * AC-06：检测到的问题写入处理台账；AC-07：未处理质量问题数据被拒绝用于分析。
 */
class QualityGateServiceTest {

    private QualityGateService service;
    private QualityRepository repo;

    @BeforeEach
    void setUp() {
        repo = new InMemoryQualityRepository();
        service = new QualityGateService(repo);
    }

    private Map<String, Object> record(String name, String region) {
        Map<String, Object> r = new HashMap<>();
        r.put("name", name);
        r.put("region", region);
        return r;
    }

    @Test
    void AC_06_检测到缺失问题写入处理台账() {
        Map<String, Object> bad = record("企业A", ""); // region 缺失
        QualityResult result = service.inspect("enterprise", 1L, bad,
                Arrays.asList("name", "region"));

        assertFalse(result.isPassed());
        assertTrue(result.getIssues().stream().anyMatch(i -> i.getType() == QualityIssue.IssueType.MISSING));
        List<QualityRepository.LedgerEntry> ledger = repo.findLedger("enterprise", 1L);
        assertFalse(ledger.isEmpty());
        assertTrue(ledger.stream().anyMatch(e -> e.getAction().contains("缺失")));
    }

    @Test
    void AC_06_质量评分生成() {
        QualityResult result = service.inspect("enterprise", 2L, record("企业B", "江苏"),
                Arrays.asList("name", "region"));
        assertTrue(result.isPassed());
        assertNotNull(result.getScore());
        assertTrue(result.getScore().doubleValue() > 0);
    }

    @Test
    void AC_07_未处理质量问题数据被拒绝用于分析() {
        service.inspect("enterprise", 3L, record("企业C", ""), Arrays.asList("name", "region"));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.assertUsableForAnalysis("enterprise", 3L));
        assertEquals("E411", ex.getErrorCode().getCode());
    }

    @Test
    void AC_07_质量通过记录可用于分析() {
        service.inspect("enterprise", 4L, record("企业D", "浙江"), Arrays.asList("name", "region"));
        assertDoesNotThrow(() -> service.assertUsableForAnalysis("enterprise", 4L));
    }

    @Test
    void AC_07_问题处理后可用于分析() {
        service.inspect("enterprise", 5L, record("企业E", ""), Arrays.asList("name", "region"));
        repo.markResolved("enterprise", 5L);
        assertDoesNotThrow(() -> service.assertUsableForAnalysis("enterprise", 5L));
    }
}
