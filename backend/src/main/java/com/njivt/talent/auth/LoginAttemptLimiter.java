package com.njivt.talent.auth;

/**
 * P2 / AC-23：登录失败限流（防口令爆破）。
 *
 * <p>修复前 auth 包内没有任何失败计数或锁定：账号已支持页面增删，
 * 爆破面比"只能改 .env 重建"的时代更大。这里做最小闭环——同一账号
 * 在窗口期内连续失败达阈值即锁定一段时间，成功登录立即清零。</p>
 *
 * <p>实现分为内存与 Redis 两种：单实例用内存即可；多实例/重启不失忆用 Redis。</p>
 */
public interface LoginAttemptLimiter {

    /** 该账号当前是否处于锁定中（true 时直接拒绝，不做口令比对）。 */
    boolean isLocked(String username);

    /** 记录一次失败；达到阈值后进入锁定状态。 */
    void recordFailure(String username);

    /** 登录成功：清零失败计数。 */
    void reset(String username);
}
