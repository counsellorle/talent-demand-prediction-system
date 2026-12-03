package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * M6 / T-053 / AC-23 / ADR-04：JWT 访问令牌签发与校验。
 * - 访问令牌有效期默认 2h（app.jwt.access-token-ttl-hours）；
 * - 过期/错误签名/篡改令牌显式抛 E401，不返回 null；
 * - secret 缺失显式抛 E900（配置错误）；
 * - 令牌禁止进 URL：本服务只产出字符串，不写 Cookie/localStorage（由前端按 ADR-04 用内存存储）。
 */
public class JwtTokenService {

    private final byte[] key;
    private final long accessTtlMs;
    private final long refreshTtlDays;

    public JwtTokenService(String secret, int accessTtlHours, int refreshTtlDays) {
        if (secret == null || secret.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.CONFIG_ERROR, "JWT_SECRET 未配置，无法签发令牌");
        }
        this.key = deriveKey(secret);
        this.accessTtlMs = accessTtlHours * 60L * 60L * 1000L;
        this.refreshTtlDays = refreshTtlDays;
    }

    /** HS256 要求密钥≥256bit；短密钥经 SHA-256 派生，保证任意配置值均可用且确定。 */
    private static byte[] deriveKey(String secret) {
        try {
            byte[] raw = secret.getBytes(StandardCharsets.UTF_8);
            if (raw.length >= 32) return raw;
            return MessageDigest.getInstance("SHA-256").digest(raw);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.CONFIG_ERROR, "JWT 密钥派生失败: " + e.getMessage());
        }
    }

    /** 签发访问令牌。 */
    public String issueAccessToken(String subject, Collection<String> roles) {
        requireSubject(subject);
        long now = System.currentTimeMillis();
        List<String> roleList = roles == null ? Collections.<String>emptyList() : new ArrayList<>(roles);
        return Jwts.builder()
                .setSubject(subject)
                .claim("roles", roleList)
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + accessTtlMs))
                .signWith(Keys.hmacShaKeyFor(key), SignatureAlgorithm.HS256)
                .compact();
    }

    /** 生成刷新令牌（不透明随机串，存 Redis/内存，7d 有效）。 */
    public String issueRefreshToken() {
        return java.util.UUID.randomUUID().toString().replace("-", "")
                + java.util.UUID.randomUUID().toString().replace("-", "");
    }

    /** 解析并校验访问令牌；任何非法/过期均显式抛 E401。 */
    public AccessTokenClaims parseAccessToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "访问令牌缺失");
        }
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(Keys.hmacShaKeyFor(key))
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            Object rolesObj = claims.get("roles");
            List<String> roles = new ArrayList<>();
            if (rolesObj instanceof Collection) {
                for (Object o : (Collection<?>) rolesObj) {
                    if (o != null) roles.add(String.valueOf(o));
                }
            }
            return new AccessTokenClaims(claims.getSubject(),
                    Collections.unmodifiableList(roles), claims.getIssuedAt(), claims.getExpiration());
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "访问令牌已过期");
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "访问令牌无效");
        }
    }

    private void requireSubject(String subject) {
        if (subject == null || subject.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "令牌主体不能为空");
        }
    }

    public long getRefreshTtlDays() { return refreshTtlDays; }
    public long getAccessTtlMs() { return accessTtlMs; }

    /** 访问令牌解析结果（不可变）。 */
    public static class AccessTokenClaims {
        private final String subject;
        private final List<String> roles;
        private final Date issuedAt;
        private final Date expiresAt;

        public AccessTokenClaims(String subject, List<String> roles, Date issuedAt, Date expiresAt) {
            this.subject = subject;
            this.roles = roles;
            this.issuedAt = issuedAt;
            this.expiresAt = expiresAt;
        }
        public String getSubject() { return subject; }
        public List<String> getRoles() { return roles; }
        public Date getIssuedAt() { return issuedAt; }
        public Date getExpiresAt() { return expiresAt; }
    }
}
