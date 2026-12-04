package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

/**
 * 账号规则（M9）：用户名/口令/角色的统一校验与小工具。
 *
 * <p>规则集中在一处，JDBC 与内存两套目录共用，避免"页面能建、登录却进不去"这类不一致。</p>
 */
public final class AccountRules {

    /** 账号：3~32 位，字母开头，允许字母/数字/下划线/中划线。 */
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_-]{2,31}$");
    private static final Pattern HAS_LETTER = Pattern.compile(".*[A-Za-z].*");
    private static final Pattern HAS_DIGIT = Pattern.compile(".*\\d.*");

    public static final String STATUS_ENABLED = "ENABLED";
    public static final String STATUS_DISABLED = "DISABLED";

    private AccountRules() {
    }

    public static String normalizeUsername(String username) {
        String v = username == null ? "" : username.trim();
        if (!USERNAME.matcher(v).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "账号需 3~32 位，以字母开头，仅含字母、数字、下划线或中划线");
        }
        return v;
    }

    /** 口令策略：≥8 位且同时含字母与数字（不引入第三方组件，规则可复核）。 */
    public static String requireStrongPassword(String password) {
        if (password == null || password.length() < 8) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "口令至少 8 位");
        }
        if (!HAS_LETTER.matcher(password).matches() || !HAS_DIGIT.matcher(password).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "口令需同时包含字母与数字");
        }
        return password;
    }

    public static Role parseRole(String role) {
        try {
            return Role.parse(role);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "角色不合法: " + role);
        }
    }

    public static String normalizeStatus(String status) {
        if (status == null || status.trim().isEmpty()) return null;
        String v = status.trim().toUpperCase();
        if (!STATUS_ENABLED.equals(v) && !STATUS_DISABLED.equals(v)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "状态仅支持 ENABLED / DISABLED");
        }
        return v;
    }

    /** 口令摘要（SHA-256 小写十六进制），与 AUTH_ACCOUNTS 现有格式一致。 */
    public static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    public static boolean matches(String hash, String rawPassword) {
        if (hash == null) return false;
        String candidate = sha256(rawPassword == null ? "" : rawPassword);
        if (hash.length() != candidate.length()) return false;
        int diff = 0;
        for (int i = 0; i < hash.length(); i++) diff |= hash.charAt(i) ^ candidate.charAt(i);
        return diff == 0;
    }

    /** 删除/停用/降级前的守卫：不能作用于自己，且不能把最后一个可用的系统管理员弄没。 */
    public static void assertNotLastSystemAdmin(String targetUsername, String targetRole,
                                                String destRole, boolean disabling,
                                                int remainingEnabledAdmins, String actor) {
        boolean wasAdmin = Role.SYSTEM_ADMIN.name().equals(targetRole);
        boolean stillAdmin = !disabling && Role.SYSTEM_ADMIN.name().equals(destRole);
        if (!wasAdmin) return;
        if (stillAdmin) return;
        if (remainingEnabledAdmins <= 1) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "不能删除或停用最后一个系统管理员（" + targetUsername + "），请先指定新的系统管理员");
        }
        if (actor != null && actor.equalsIgnoreCase(targetUsername)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "不能停用或降级自己（" + actor + "），请由其他系统管理员操作");
        }
    }
}
