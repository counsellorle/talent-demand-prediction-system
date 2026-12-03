package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;

import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * M6 / T-056 / AC-23/24 / INV-06 / C-08：关键操作双人复核。
 *
 * - sensitive_operations 清单内的操作须两名不同人员（申请人 + 复核人）方可生效（AC-23）；
 * - 未经复核、自审自批直接拒绝（AC-24）；
 * - 业务数据审批（BUSINESS_DATA_APPROVE 及课程审批/调整确认）系统管理员不得作为复核人（INV-06）；
 * - 清单可配置（大小写不敏感）；非敏感操作无需复核。
 */
public class DualReviewService {

    /** 默认敏感操作清单（plan.md 8.2 sensitive_operations）。 */
    public static final Collection<String> DEFAULT_SENSITIVE_OPS = Arrays.asList(
            "PERMISSION_APPROVE", "SECURITY_POLICY_CONFIG", "AUDIT_POLICY_CONFIG",
            "SYSTEM_CONFIG", "BACKUP_RESTORE", "BUSINESS_DATA_APPROVE",
            "COURSE_UPDATE_APPROVE", "ADJUSTMENT_CONFIRM");

    /** 用户ID → 角色 解析器；生产由用户仓储注入，测试可自定义。 */
    public interface RoleResolver {
        Role resolve(String userId);
    }

    private final Set<String> sensitiveOps;
    private final RoleResolver roleResolver;

    public DualReviewService() {
        this(DEFAULT_SENSITIVE_OPS, userId -> null);
    }

    public DualReviewService(Collection<String> sensitiveOps) {
        this(sensitiveOps, userId -> null);
    }

    public DualReviewService(Collection<String> sensitiveOps, RoleResolver roleResolver) {
        this.sensitiveOps = new HashSet<>();
        if (sensitiveOps != null) {
            for (String op : sensitiveOps) {
                if (op != null && !op.trim().isEmpty()) this.sensitiveOps.add(norm(op));
            }
        }
        this.roleResolver = roleResolver == null ? (userId -> null) : roleResolver;
    }

    /** 是否敏感操作（大小写不敏感）。 */
    public boolean isSensitive(String operation) {
        return operation != null && sensitiveOps.contains(norm(operation));
    }

    /**
     * 执行操作：敏感操作须双人复核；非敏感操作直接通过。
     *
     * @param operation 操作标识
     * @param applicant 申请人ID
     * @param reviewer  复核人ID（敏感操作必填且与申请人不同）
     */
    public ReviewResult executeSensitive(String operation, String applicant, String reviewer) {
        boolean sensitive = isSensitive(operation);
        if (!sensitive) {
            return new ReviewResult(operation, applicant, null, false, true, new Date());
        }
        requireText(applicant, "申请人");
        if (reviewer == null || reviewer.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.FORBIDDEN,
                    "关键操作[" + operation + "]须经双人复核后方可生效，缺少复核人");
        }
        if (applicant.equals(reviewer)) {
            throw new BusinessException(ErrorCode.FORBIDDEN,
                    "关键操作[" + operation + "]不得由同一人自审自批");
        }
        // INV-06：业务数据审批类操作，系统管理员不得作为复核人
        if (isBusinessApproval(operation)) {
            Role reviewerRole = roleResolver.resolve(reviewer);
            if (reviewerRole == Role.SYSTEM_ADMIN) {
                throw new BusinessException(ErrorCode.FORBIDDEN,
                        "关键操作[" + operation + "]系统管理员不得参与业务数据审批（职责边界）");
            }
        }
        return new ReviewResult(operation, applicant, reviewer, true, true, new Date());
    }

    private boolean isBusinessApproval(String operation) {
        String op = norm(operation);
        return "BUSINESS_DATA_APPROVE".equals(op)
                || "COURSE_UPDATE_APPROVE".equals(op)
                || "ADJUSTMENT_CONFIRM".equals(op);
    }

    private void requireText(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, label + "不能为空");
        }
    }

    private static String norm(String s) {
        return s.trim().toUpperCase(Locale.ROOT);
    }

    /** 复核结果（不可变）。 */
    public static class ReviewResult {
        private final String operation;
        private final String applicant;
        private final String reviewer;
        private final boolean sensitive;
        private final boolean approved;
        private final Date reviewedAt;

        public ReviewResult(String operation, String applicant, String reviewer,
                            boolean sensitive, boolean approved, Date reviewedAt) {
            this.operation = operation;
            this.applicant = applicant;
            this.reviewer = reviewer;
            this.sensitive = sensitive;
            this.approved = approved;
            this.reviewedAt = reviewedAt;
        }
        public String getOperation() { return operation; }
        public String getApplicant() { return applicant; }
        public String getReviewer() { return reviewer; }
        public boolean isSensitive() { return sensitive; }
        public boolean isApproved() { return approved; }
        public Date getReviewedAt() { return reviewedAt; }
    }
}
