package com.njivt.talent.governance;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * T-012 / INV-01：入库前统一校验溯源三字段，缺失则显式拒绝，不静默补默认值。
 * 校验项为 source_channel / collected_at / source_ref，三者全部非空方可通过。
 */
@Component
public class SourceTraceValidator {

    /**
     * 校验记录的来源溯源信息。
     *
     * @param source 待入库记录（须实现 TraceableSource）
     * @throws BusinessException 当记录为 null 或任一溯源字段缺失时抛出（E410）
     */
    public void validate(TraceableSource source) {
        if (source == null) {
            throw new BusinessException(ErrorCode.SOURCE_TRACE_MISSING, "记录为空");
        }
        requireNotBlank(source.getSourceChannel(), "sourceChannel");
        if (source.getCollectedAt() == null) {
            throw new BusinessException(ErrorCode.SOURCE_TRACE_MISSING, "collectedAt 缺失");
        }
        requireNotBlank(source.getSourceRef(), "sourceRef");
    }

    private void requireNotBlank(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.SOURCE_TRACE_MISSING, field + " 缺失");
        }
    }
}
