package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M6 / T-053 / AC-23 / ADR-04：JWT 访问令牌签发与校验（先证后码）。
 * - 签发后 subject/角色可解析；
 * - 有效期 2h（可配置）；
 * - 过期令牌、错误签名令牌显式拒绝，不返回 null；
 * - secret 缺失时显式失败。
 */
class JwtTokenServiceTest {

    private static final String SECRET = "m6-jwt-secret-for-unit-test-at-least-32-chars";

    @Test
    void ac23_签发令牌可解析出subject与角色() {
        JwtTokenService svc = new JwtTokenService(SECRET, 2, 7);
        String token = svc.issueAccessToken("analyst-01", Arrays.asList("DATA_ANALYST", "TEACHER"));
        assertNotNull(token);
        assertFalse(token.isEmpty());
        JwtTokenService.AccessTokenClaims claims = svc.parseAccessToken(token);
        assertEquals("analyst-01", claims.getSubject());
        assertTrue(claims.getRoles().contains("DATA_ANALYST"));
        assertTrue(claims.getRoles().contains("TEACHER"));
        assertNotNull(claims.getExpiresAt(), "令牌须携带有效期");
    }

    @Test
    void ac23_过期令牌被显式拒绝() {
        // ttl=0 分钟级构造：用 -1 小时确保已过期
        JwtTokenService svc = new JwtTokenService(SECRET, -1, 7);
        String token = svc.issueAccessToken("user", Arrays.asList("TEACHER"));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.parseAccessToken(token));
        assertEquals("E401", ex.getErrorCode().getCode(), "过期须按未认证处理");
    }

    @Test
    void ac23_错误签名令牌被显式拒绝() {
        JwtTokenService svc = new JwtTokenService(SECRET, 2, 7);
        JwtTokenService other = new JwtTokenService("another-completely-different-secret-32chars", 2, 7);
        String token = other.issueAccessToken("user", Arrays.asList("TEACHER"));
        BusinessException ex = assertThrows(BusinessException.class, () -> svc.parseAccessToken(token));
        assertEquals("E401", ex.getErrorCode().getCode());
    }

    @Test
    void ac23_篡改令牌被显式拒绝() {
        JwtTokenService svc = new JwtTokenService(SECRET, 2, 7);
        String token = svc.issueAccessToken("user", Arrays.asList("TEACHER"));
        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertThrows(BusinessException.class, () -> svc.parseAccessToken(tampered));
    }

    @Test
    void ac23_空secret显式失败() {
        // 配置缺失时构造即快速失败（ADR-09 启动时集中校验）
        BusinessException ex = assertThrows(BusinessException.class,
                () -> new JwtTokenService("", 2, 7));
        assertEquals("E900", ex.getErrorCode().getCode(), "配置缺失须报配置错误");
    }

    @Test
    void ac23_有效期默认2小时() {
        JwtTokenService svc = new JwtTokenService(SECRET, 2, 7);
        JwtTokenService.AccessTokenClaims claims = svc.parseAccessToken(
                svc.issueAccessToken("user", Arrays.asList("TEACHER")));
        long deltaMs = claims.getExpiresAt().getTime() - claims.getIssuedAt().getTime();
        assertEquals(2L * 60 * 60 * 1000, deltaMs, "访问令牌有效期应为 2h");
    }
}
