package com.njivt.talent.governance;

import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-012 溯源校验测试（先证后码）。
 * AC-02：缺来源信息记录被拒绝入库；INV-01：溯源三字段缺一不可。
 */
class SourceTraceValidatorTest {

    private final SourceTraceValidator validator = new SourceTraceValidator();

    @Test
    void AC_02_缺来源渠道被拒绝入库() {
        TraceableSource src = new TestSource("", new Date(), "https://example.com/job/1");
        BusinessException ex = assertThrows(BusinessException.class, () -> validator.validate(src));
        assertEquals("E410", ex.getErrorCode().getCode());
        assertTrue(ex.getMessage().contains("sourceChannel"));
    }

    @Test
    void AC_02_缺采集时间被拒绝入库() {
        TraceableSource src = new TestSource("招聘平台公开信息", null, "https://example.com/job/1");
        assertThrows(BusinessException.class, () -> validator.validate(src));
    }

    @Test
    void AC_02_缺来源出处被拒绝入库() {
        TraceableSource src = new TestSource("招聘平台公开信息", new Date(), "");
        assertThrows(BusinessException.class, () -> validator.validate(src));
    }

    @Test
    void AC_02_三字段齐全时校验通过() {
        TraceableSource src = new TestSource("招聘平台公开信息", new Date(), "https://example.com/job/1");
        assertDoesNotThrow(() -> validator.validate(src));
    }

    /** 测试载体：模拟任一业务主题表记录。 */
    private static class TestSource implements TraceableSource {
        private final String sourceChannel;
        private final Date collectedAt;
        private final String sourceRef;

        TestSource(String sourceChannel, Date collectedAt, String sourceRef) {
            this.sourceChannel = sourceChannel;
            this.collectedAt = collectedAt;
            this.sourceRef = sourceRef;
        }

        @Override public String getSourceChannel() { return sourceChannel; }
        @Override public Date getCollectedAt() { return collectedAt; }
        @Override public String getSourceRef() { return sourceRef; }
    }
}
