package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据库账号目录（M9）：账号可增删改，登录仍按 SHA-256 摘要比对。
 *
 * <p>初始化策略：表为空时用环境变量 AUTH_ACCOUNTS 做一次种子导入（source=ENV），
 * 之后以库为准——页面改过的角色/口令/状态不会被重启覆盖。这样既保留原有"零配置可登录"，
 * 又让系统管理员能在页面上维护账号，不必改 .env 重建容器。</p>
 */
public class JdbcUserDirectory implements AuthService.UserDirectory, AccountAdmin {

    private final JdbcTemplate jdbc;
    private final String seedConfig;
    private volatile boolean seeded;

    public JdbcUserDirectory(JdbcTemplate jdbc, String seedConfig) {
        this.jdbc = jdbc;
        this.seedConfig = seedConfig;
    }

    // ------------------------------------------------------------------ 认证

    @Override
    public boolean verify(String username, String password) {
        ensureSeeded();
        Map<String, Object> row = findRaw(username);
        if (row == null) return false;
        if (!AccountRules.STATUS_ENABLED.equals(String.valueOf(row.get("status")))) return false;
        String stored = String.valueOf(row.get("password_hash"));
        if (!AccountRules.matches(stored, password)) return false;
        // P1：历史无盐摘要登录成功后重写为 PBKDF2，存量账号随登录逐步升级
        if (AccountRules.needsUpgrade(stored)) {
            upgradePasswordHash(username, password);
        }
        return true;
    }

    @Override
    public Role roleOf(String username) {
        ensureSeeded();
        List<String> roles = jdbc.query("SELECT role FROM sys_account WHERE username = ?",
                (rs, i) -> rs.getString("role"), username);
        return roles.isEmpty() ? null : AccountRules.parseRole(roles.get(0));
    }

    @Override
    public List<AuthService.AccountView> listAccounts() {
        List<AuthService.AccountView> out = new ArrayList<AuthService.AccountView>();
        for (AccountRecord r : list()) {
            out.add(new AuthService.AccountView(r.getUsername(),
                    r.getRole() == null ? null : Role.parse(r.getRole()), r.getStatus()));
        }
        return out;
    }

    @Override
    public void touchLogin(String username) {
        try {
            jdbc.update("UPDATE sys_account SET last_login_at = CURRENT_TIMESTAMP WHERE username = ?", username);
        } catch (RuntimeException ignored) {
            // 登录时间只是辅助信息，写入失败不应影响登录本身
        }
    }

    /** 把历史 SHA-256 摘要原地升级为 PBKDF2；失败不阻断登录（下次登录会再试）。 */
    private void upgradePasswordHash(String username, String rawPassword) {
        try {
            jdbc.update("UPDATE sys_account SET password_hash = ? WHERE username = ?",
                    AccountRules.hash(rawPassword), username);
        } catch (RuntimeException ignored) {
            // 摘要升级是后台优化，失败不影响本次登录
        }
    }

    // ------------------------------------------------------------------ 管理

    @Override
    public List<AccountRecord> list() {
        ensureSeeded();
        return jdbc.query("SELECT * FROM sys_account ORDER BY id", RECORD);
    }

    @Override
    public AccountRecord create(String username, String password, String role, String remark) {
        ensureSeeded();
        String name = AccountRules.normalizeUsername(username);
        AccountRules.requireStrongPassword(password);
        Role parsed = AccountRules.parseRole(role);
        if (findRaw(name) != null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "账号已存在: " + name);
        }
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO sys_account (username, password_hash, role, status, source, remark)"
                            + " VALUES (?, ?, ?, ?, 'DB', ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name);
            ps.setString(2, AccountRules.hash(password));
            ps.setString(3, parsed.name());
            ps.setString(4, AccountRules.STATUS_ENABLED);
            ps.setString(5, remark);
            return ps;
        }, keys);
        Number id = keys.getKey();
        return byId(id == null ? null : id.longValue());
    }

    @Override
    public AccountRecord update(Long id, String role, String status, String password, String remark, String actor) {
        AccountRecord current = byId(id);
        if (current == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "账号不存在: " + id);
        }
        String nextRole = role == null ? current.getRole() : AccountRules.parseRole(role).name();
        String nextStatus = status == null ? current.getStatus() : AccountRules.normalizeStatus(status);
        boolean disabling = AccountRules.STATUS_DISABLED.equals(nextStatus);
        if (!nextRole.equals(current.getRole()) || disabling) {
            AccountRules.assertNotLastSystemAdmin(current.getUsername(), current.getRole(),
                    nextRole, disabling, countEnabledAdmins(), actor);
        }
        if (disabling && actor != null && actor.equalsIgnoreCase(current.getUsername())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不能停用自己的账号: " + actor);
        }
        if (password != null && !password.isEmpty()) {
            AccountRules.requireStrongPassword(password);
        }
        jdbc.update("UPDATE sys_account SET role = ?, status = ?, remark = ?,"
                        + " password_hash = COALESCE(?, password_hash) WHERE id = ?",
                nextRole, nextStatus, remark == null ? current.getRemark() : remark,
                password == null || password.isEmpty() ? null : AccountRules.hash(password), id);
        return byId(id);
    }

    @Override
    public void delete(Long id, String actor) {
        AccountRecord current = byId(id);
        if (current == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "账号不存在: " + id);
        }
        if (actor != null && actor.equalsIgnoreCase(current.getUsername())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不能删除自己的账号: " + actor);
        }
        AccountRules.assertNotLastSystemAdmin(current.getUsername(), current.getRole(),
                null, true, countEnabledAdmins(), actor);
        jdbc.update("DELETE FROM sys_account WHERE id = ?", id);
    }

    // ------------------------------------------------------------------ 内部

    private int countEnabledAdmins() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM sys_account WHERE role = ? AND status = ?",
                Integer.class, Role.SYSTEM_ADMIN.name(), AccountRules.STATUS_ENABLED);
        return n == null ? 0 : n;
    }

    private AccountRecord byId(Long id) {
        if (id == null) return null;
        List<AccountRecord> rows = jdbc.query("SELECT * FROM sys_account WHERE id = ?", RECORD, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> findRaw(String username) {
        if (username == null || username.trim().isEmpty()) return null;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_account WHERE username = ?", username.trim());
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 表为空时用 AUTH_ACCOUNTS 初始化（不覆盖已有账号）。 */
    private void ensureSeeded() {
        if (seeded) return;
        synchronized (this) {
            if (seeded) return;
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM sys_account", Integer.class);
            if (count != null && count == 0 && seedConfig != null && !seedConfig.trim().isEmpty()) {
                for (Map.Entry<String, String[]> e : parseSeed(seedConfig).entrySet()) {
                    try {
                        jdbc.update("INSERT INTO sys_account (username, password_hash, role, status, source)"
                                        + " VALUES (?, ?, ?, 'ENABLED', 'ENV')",
                                e.getKey(), e.getValue()[0], e.getValue()[1]);
                    } catch (RuntimeException ignore) {
                        // 重复键说明已被并发写入，忽略即可
                    }
                }
            }
            seeded = true;
        }
    }

    /** 解析 username:sha256:ROLE，返回保持顺序的映射。 */
    static Map<String, String[]> parseSeed(String config) {
        Map<String, String[]> out = new LinkedHashMap<String, String[]>();
        for (String item : config.split(",")) {
            String[] parts = item.trim().split(":");
            if (parts.length != 3) continue;
            String username = parts[0].trim();
            String hash = parts[1].trim();
            String role;
            try {
                role = Role.parse(parts[2]).name();
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (!username.isEmpty() && !hash.isEmpty()) {
                out.put(username, new String[]{hash, role});
            }
        }
        return out;
    }

    private static final RowMapper<AccountRecord> RECORD = (rs, i) -> {
        String role = rs.getString("role");
        String roleLabel;
        try {
            roleLabel = Role.parse(role).getLabel();
        } catch (RuntimeException e) {
            roleLabel = role;
        }
        Timestamp last = rs.getTimestamp("last_login_at");
        Timestamp created = rs.getTimestamp("created_at");
        return new AccountRecord(rs.getLong("id"), rs.getString("username"), role, roleLabel,
                rs.getString("status"), rs.getString("source"), rs.getString("remark"),
                last == null ? null : new Date(last.getTime()),
                created == null ? null : new Date(created.getTime()));
    };
}
