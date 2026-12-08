package com.njivt.talent.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P1 / REQ-17 / INV-06：口令摘要必须加盐且可平滑升级（先证后码）。
 *
 * <p>修复前 {@code AccountRules.sha256} 是裸 SHA-256：同一口令摘要恒定，
 * 彩虹表可直接反查，且多账号同口令在库里长得一样。这里要求：</p>
 * <ul>
 *   <li>新密码一律 PBKDF2 + 随机盐（同口令两次摘要不同）；</li>
 *   <li>历史 64 位十六进制 SHA-256 摘要仍可登录（不锁死存量账号）；</li>
 *   <li>历史摘要需被标记为「待升级」，登录成功后由目录层重写为 PBKDF2；</li>
 *   <li>错误口令、空摘要、空口令一律不通过。</li>
 * </ul>
 */
class PasswordHashTest {

    private static final String RAW = "Strong123";

    @Test
    void 新口令使用PBKDF2加盐格式() {
        String hash = AccountRules.hash(RAW);
        assertTrue(hash.startsWith("pbkdf2$"), "新摘要应为 pbkdf2$ 前缀，实际：" + hash);
        assertFalse(hash.contains(RAW), "摘要不得包含明文");
    }

    @Test
    void 同一口令两次摘要不同() {
        String a = AccountRules.hash(RAW);
        String b = AccountRules.hash(RAW);
        assertNotEquals(a, b, "随机盐应让同口令摘要不同，否则彩虹表仍可批量命中");
        assertTrue(AccountRules.matches(a, RAW));
        assertTrue(AccountRules.matches(b, RAW));
    }

    @Test
    void 正确口令通过错误口令不通过() {
        String hash = AccountRules.hash(RAW);
        assertTrue(AccountRules.matches(hash, RAW));
        assertFalse(AccountRules.matches(hash, "Strong124"));
        assertFalse(AccountRules.matches(hash, ""));
        assertFalse(AccountRules.matches(hash, null));
    }

    @Test
    void 兼容历史SHA256摘要() {
        String legacy = AccountRules.sha256(RAW);
        assertEquals(64, legacy.length(), "历史摘要应为 64 位十六进制");
        assertTrue(AccountRules.matches(legacy, RAW), "存量账号不得因升级而无法登录");
        assertFalse(AccountRules.matches(legacy, "wrong-pass"));
    }

    @Test
    void 历史摘要标记为待升级() {
        assertTrue(AccountRules.needsUpgrade(AccountRules.sha256(RAW)));
        assertFalse(AccountRules.needsUpgrade(AccountRules.hash(RAW)));
        assertFalse(AccountRules.needsUpgrade(null), "空摘要不应触发升级（无账号可升级）");
    }

    @Test
    void 非法摘要不通过且不抛异常() {
        assertFalse(AccountRules.matches(null, RAW));
        assertFalse(AccountRules.matches("", RAW));
        assertFalse(AccountRules.matches("pbkdf2$broken", RAW));
        assertFalse(AccountRules.matches("not-a-hash", RAW));
    }

    @Test
    void 摘要长度适配库表列宽() {
        String hash = AccountRules.hash(RAW);
        assertTrue(hash.length() <= 128, "摘要长度需适配 VARCHAR(128) 列宽，实际：" + hash.length());
    }
}
