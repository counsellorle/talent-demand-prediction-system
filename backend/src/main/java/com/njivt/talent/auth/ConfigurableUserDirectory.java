package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M6 / T-053：可配置用户凭证目录（内存实现）。
 *
 * <p>账号来自配置 app.auth.accounts（格式 username:sha256(password):ROLE，逗号分隔）；
 * 口令以 SHA-256 摘要比对，明文不入库；无配置时拒绝所有登录（失败显式，不提供默认弱口令）。</p>
 *
 * <p>M9：同时实现 {@link AccountAdmin}，让没有数据库的联调/测试环境也能走通
 * "新增账号 → 用新账号登录"的完整链路；进程重启后回到配置基线（符合"内存模式不持久"的既定语义）。</p>
 */
public class ConfigurableUserDirectory implements AuthService.UserDirectory, AccountAdmin {

    private final Map<String, Account> accounts = new LinkedHashMap<String, Account>();
    private long sequence = 0;

    public ConfigurableUserDirectory(String accountsConfig) {
        if (accountsConfig == null || accountsConfig.trim().isEmpty()) return;
        for (Map.Entry<String, String[]> e : JdbcUserDirectory.parseSeed(accountsConfig).entrySet()) {
            accounts.put(e.getKey(), new Account(++sequence, e.getKey(), e.getValue()[0],
                    AccountRules.parseRole(e.getValue()[1]), AccountRules.STATUS_ENABLED, "ENV", null));
        }
    }

    @Override
    public boolean verify(String username, String password) {
        Account a = accounts.get(username);
        if (a == null || !AccountRules.STATUS_ENABLED.equals(a.status)) return false;
        if (!AccountRules.matches(a.passwordHash, password)) return false;
        // P1：历史无盐摘要登录成功后升级为 PBKDF2
        if (AccountRules.needsUpgrade(a.passwordHash)) {
            synchronized (this) {
                a.passwordHash = AccountRules.hash(password);
            }
        }
        return true;
    }

    @Override
    public Role roleOf(String username) {
        Account a = accounts.get(username);
        return a == null ? null : a.role;
    }

    /** 账号清单（脱敏）：只返回用户名与角色，不返回口令摘要。 */
    @Override
    public List<AuthService.AccountView> listAccounts() {
        List<AuthService.AccountView> out = new ArrayList<AuthService.AccountView>();
        for (Account a : accounts.values()) {
            out.add(new AuthService.AccountView(a.username, a.role, a.status));
        }
        return out;
    }

    // ------------------------------------------------------------------ 管理（内存）

    @Override
    public List<AccountRecord> list() {
        List<AccountRecord> out = new ArrayList<AccountRecord>();
        for (Account a : accounts.values()) {
            out.add(toRecord(a));
        }
        return out;
    }

    @Override
    public synchronized AccountRecord create(String username, String password, String role, String remark) {
        String name = AccountRules.normalizeUsername(username);
        AccountRules.requireStrongPassword(password);
        Role parsed = AccountRules.parseRole(role);
        if (accounts.containsKey(name)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "账号已存在: " + name);
        }
        Account a = new Account(++sequence, name, AccountRules.hash(password), parsed,
                AccountRules.STATUS_ENABLED, "DB", remark);
        accounts.put(name, a);
        return toRecord(a);
    }

    @Override
    public synchronized AccountRecord update(Long id, String role, String status, String password,
                                             String remark, String actor) {
        Account a = byId(id);
        String nextRole = role == null ? a.role.name() : AccountRules.parseRole(role).name();
        String nextStatus = status == null ? a.status : AccountRules.normalizeStatus(status);
        boolean disabling = AccountRules.STATUS_DISABLED.equals(nextStatus);
        if (!nextRole.equals(a.role.name()) || disabling) {
            AccountRules.assertNotLastSystemAdmin(a.username, a.role.name(), nextRole,
                    disabling, countEnabledAdmins(), actor);
        }
        if (disabling && actor != null && actor.equalsIgnoreCase(a.username)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不能停用自己的账号: " + actor);
        }
        if (password != null && !password.isEmpty()) {
            AccountRules.requireStrongPassword(password);
            a.passwordHash = AccountRules.hash(password);
        }
        a.role = AccountRules.parseRole(nextRole);
        a.status = nextStatus;
        if (remark != null) a.remark = remark;
        return toRecord(a);
    }

    @Override
    public synchronized void delete(Long id, String actor) {
        Account a = byId(id);
        if (actor != null && actor.equalsIgnoreCase(a.username)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不能删除自己的账号: " + actor);
        }
        AccountRules.assertNotLastSystemAdmin(a.username, a.role.name(), null, true,
                countEnabledAdmins(), actor);
        accounts.remove(a.username);
    }

    private int countEnabledAdmins() {
        int n = 0;
        for (Account a : accounts.values()) {
            if (a.role == Role.SYSTEM_ADMIN && AccountRules.STATUS_ENABLED.equals(a.status)) n++;
        }
        return n;
    }

    private Account byId(Long id) {
        for (Account a : accounts.values()) {
            if (id != null && a.id == id) return a;
        }
        throw new BusinessException(ErrorCode.NOT_FOUND, "账号不存在: " + id);
    }

    private AccountRecord toRecord(Account a) {
        return new AccountRecord(a.id, a.username, a.role.name(), a.role.getLabel(),
                a.status, a.source, a.remark, null, null);
    }

    /** 供冒烟/联调生成摘要：echo -n 口令 | sha256sum。 */
    public static String sha256(String value) {
        return AccountRules.sha256(value);
    }

    /** 只读快照，便于排查（不含摘要）。 */
    public List<String> usernames() {
        return new ArrayList<String>(accounts.keySet());
    }

    private static final class Account {
        final long id;
        final String username;
        String passwordHash;
        Role role;
        String status;
        final String source;
        String remark;

        Account(long id, String username, String passwordHash, Role role,
                String status, String source, String remark) {
            this.id = id;
            this.username = username;
            this.passwordHash = passwordHash;
            this.role = role;
            this.status = status;
            this.source = source;
            this.remark = remark;
        }
    }
}
