package com.njivt.talent.governance.service;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.governance.domain.QualityIssue;
import com.njivt.talent.governance.domain.QualityResult;
import com.njivt.talent.governance.repository.QualityRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * T-017/T-018 质量检测与门禁服务（INV-02 落地）。
 * - inspect：按必填字段做缺失检测，生成质量评分，问题写入处理台账；
 * - assertUsableForAnalysis：分析/报告前校验，存在未处理问题则显式拒绝（E411），不以空值冒充。
 */
public class QualityGateService {
    private final QualityRepository repository;

    public QualityGateService(QualityRepository repository) {
        this.repository = repository;
    }

    /**
     * 检测记录质量并落库。
     *
     * @param bizType       对象类型（enterprise/position/...）
     * @param bizId         对象 ID
     * @param record        待检测记录的字段映射
     * @param requiredFields 必填字段列表
     * @return 检测结果（评分、问题、是否通过）
     */
    public QualityResult inspect(String bizType, Long bizId, Map<String, Object> record,
                                 List<String> requiredFields) {
        List<QualityIssue> issues = new ArrayList<>();
        if (record == null) {
            issues.add(new QualityIssue(QualityIssue.IssueType.MISSING, "record", "记录为空"));
        } else {
            for (String field : requiredFields) {
                Object value = record.get(field);
                if (isBlank(value)) {
                    issues.add(new QualityIssue(QualityIssue.IssueType.MISSING, field, "必填字段缺失"));
                }
            }
        }

        // 质量评分：满分 100，每个问题扣 100/必填字段数，最低 0
        int total = Math.max(1, requiredFields == null ? 1 : requiredFields.size());
        BigDecimal deduction = BigDecimal.valueOf(100).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
        BigDecimal score = BigDecimal.valueOf(100)
                .subtract(deduction.multiply(BigDecimal.valueOf(issues.size())))
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        boolean passed = issues.isEmpty();

        // 问题写入处理台账（INV-02 / AC-06）
        for (QualityIssue issue : issues) {
            repository.appendLedger(bizType, bizId,
                    "缺失检测-" + issue.getType().name(),
                    "字段[" + issue.getField() + "] " + issue.getDetail());
        }
        repository.appendLedger(bizType, bizId, "质量评分", "score=" + score);
        repository.saveQuality(bizType, bizId, score, !passed);

        return new QualityResult(score, issues, passed);
    }

    /**
     * 分析/报告前的门禁校验（AC-07）。存在未处理问题时拒绝，失败显式。
     */
    public void assertUsableForAnalysis(String bizType, Long bizId) {
        if (repository.hasUnresolvedIssues(bizType, bizId)) {
            throw new BusinessException(ErrorCode.QUALITY_GATE_BLOCKED,
                    bizType + "#" + bizId + " 存在未处理质量问题，禁止用于分析");
        }
    }

    private boolean isBlank(Object value) {
        return value == null || (value instanceof String && ((String) value).trim().isEmpty());
    }
}
