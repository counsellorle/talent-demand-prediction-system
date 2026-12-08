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

    /** 口令摘要（PBKDF2-HMAC-SHA256 + 16 字节随机盐），格式：pbkdf2$迭代次数$盐$摘要。 */
    private static final String PBKDF2_PREFIX = "pbkdf2$";
    private static final String PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256";
    /**
     * 迭代次数：60000 → 600000（OWASP 对 PBKDF2-HMAC-SHA256 的推荐量级）。
     * 摘要格式自带迭代次数，存量 60000 的摘要按自身值校验，登录成功后自动改写为当前值。
     */
    private static final int PBKDF2_ITERATIONS = 600000;
    private static final int PBKDF2_KEY_BITS = 256;
    private static final int SALT_BYTES = 16;
    private static final java.util.regex.Pattern LEGACY_SHA256 =
            java.util.regex.Pattern.compile("^[0-9a-f]{64}$");

    private AccountRules() {
    }

    /**
     * 口令摘要（P1 / INV-06）：PBKDF2 + 随机盐。
     *
     * <p>修复前是裸 SHA-256：同一口令摘要恒定，多账号同口令在库里长得一样，
     * 彩虹表可直接反查。加盐后同口令两次摘要不同，必须先算 KDF 才能比对。</p>
     */
    public static String hash(String value) {
        if (value == null) {
            throw new IllegalArgumentException("口令不能为空");
        }
        byte[] salt = new byte[SALT_BYTES];
        new java.security.SecureRandom().nextBytes(salt);
        byte[] derived = pbkdf2(value.toCharArray(), salt, PBKDF2_ITERATIONS);
        java.util.Base64.Encoder enc = java.util.Base64.getUrlEncoder().withoutPadding();
        return PBKDF2_PREFIX + PBKDF2_ITERATIONS + "$"
                + enc.encodeToString(salt) + "$" + enc.encodeToString(derived);
    }

    /**
     * 口令比对：兼容历史 SHA-256 摘要（64 位十六进制），否则按固定时间比较避免计时侧信道。
     * 任何格式异常都返回 false，不抛异常（登录路径不应因脏数据 500）。
     */
    public static boolean matches(String hash, String rawPassword) {
        if (hash == null || hash.isEmpty()) return false;
        String raw = rawPassword == null ? "" : rawPassword;
        try {
            if (hash.startsWith(PBKDF2_PREFIX)) {
                String[] parts = hash.split("\\$");
                if (parts.length != 4) return false;
                int iterations = Integer.parseInt(parts[1]);
                byte[] salt = java.util.Base64.getUrlDecoder().decode(parts[2]);
                byte[] expected = java.util.Base64.getUrlDecoder().decode(parts[3]);
                byte[] actual = pbkdf2(raw.toCharArray(), salt, iterations);
                return java.security.MessageDigest.isEqual(expected, actual);
            }
            if (LEGACY_SHA256.matcher(hash).matches()) {
                return java.security.MessageDigest.isEqual(
                        hash.getBytes(StandardCharsets.UTF_8),
                        sha256(raw).getBytes(StandardCharsets.UTF_8));
            }
        } catch (RuntimeException e) {
            return false;
        }
        return false;
    }

    /**
     * 该摘要是否需要重写：
     * - 历史无盐 SHA-256（64 位十六进制）；
     * - PBKDF2 但迭代次数低于当前标准（60000 → 600000 的存量账号随登录升级）。
     */
    public static boolean needsUpgrade(String hash) {
        if (hash == null || hash.isEmpty()) return false;
        if (LEGACY_SHA256.matcher(hash).matches()) return true;
        if (!hash.startsWith(PBKDF2_PREFIX)) return false;
        String[] parts = hash.split("\\$");
        if (parts.length != 4) return true; // 结构异常：用新格式覆盖
        try {
            return Integer.parseInt(parts[1]) < PBKDF2_ITERATIONS;
        } catch (NumberFormatException e) {
            return true;
        }
    }

    /** 当前迭代次数（测试与诊断用）。 */
    public static int currentIterations() {
        return PBKDF2_ITERATIONS;
    }

    private static byte[] pbkdf2(char[] password, byte[] salt, int iterations) {
        try {
            javax.crypto.SecretKeyFactory factory =
                    javax.crypto.SecretKeyFactory.getInstance(PBKDF2_ALGORITHM);
            javax.crypto.spec.PBEKeySpec spec =
                    new javax.crypto.spec.PBEKeySpec(password, salt, iterations, PBKDF2_KEY_BITS);
            byte[] encoded = factory.generateSecret(spec).getEncoded();
            spec.clearPassword();
            return encoded;
        } catch (Exception e) {
            throw new IllegalStateException("PBKDF2 不可用", e);
        }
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

    /** 历史摘要算法（SHA-256 小写十六进制）：仅用于校验存量账号与 AUTH_ACCOUNTS 种子，新口令一律走 {@link #hash}。 */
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
