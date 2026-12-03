package com.njivt.talent.auth;

/**
 * M6 / T-054 / ADR-04：刷新令牌存储契约。
 * 生产用 Redis（7d TTL），测试/联调用 InMemory；两者共享同一语义。
 */
public interface RefreshTokenStore {

    /** 保存用户的刷新令牌，ttlDays 天后过期；同一用户旧令牌被覆盖。 */
    void save(String subject, String refreshToken, long ttlDays);

    /** 校验令牌是否对该用户有效且未过期。 */
    boolean isValid(String subject, String refreshToken);

    /** 失效该用户的刷新令牌（重新登录/登出）。 */
    void revoke(String subject);
}
