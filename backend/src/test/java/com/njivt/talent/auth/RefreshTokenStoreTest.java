package com.njivt.talent.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M6 / T-054 / ADR-04：刷新令牌存储（7d、失效后重新登录）。
 * 用 InMemory 实现验证存储契约；Redis 实现共用同一接口。
 */
class RefreshTokenStoreTest {

    @Test
    void 刷新令牌可保存与校验() {
        RefreshTokenStore store = new InMemoryRefreshTokenStore();
        store.save("user-01", "refresh-token-A", 7);
        assertTrue(store.isValid("user-01", "refresh-token-A"));
        assertFalse(store.isValid("user-01", "wrong-token"));
        assertFalse(store.isValid("other-user", "refresh-token-A"));
    }

    @Test
    void 刷新令牌失效后不可再用于刷新() {
        RefreshTokenStore store = new InMemoryRefreshTokenStore();
        store.save("user-01", "token-A", 7);
        assertTrue(store.isValid("user-01", "token-A"));
        store.revoke("user-01");
        assertFalse(store.isValid("user-01", "token-A"), "失效后须重新登录");
    }

    @Test
    void 同一用户重新登录覆盖旧令牌() {
        RefreshTokenStore store = new InMemoryRefreshTokenStore();
        store.save("user-01", "old", 7);
        store.save("user-01", "new", 7);
        assertFalse(store.isValid("user-01", "old"), "旧刷新令牌须失效（单端有效）");
        assertTrue(store.isValid("user-01", "new"));
    }

    @Test
    void 过期刷新令牌不可再用() throws Exception {
        RefreshTokenStore store = new InMemoryRefreshTokenStore();
        // ttlDays 以天为单位；传极小值在 InMemory 中用负数立即过期
        store.save("user-01", "expired", -1);
        assertFalse(store.isValid("user-01", "expired"));
    }
}
