package com.njivt.talent.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/**
 * M6 / T-053：可配置用户凭证目录。
 * - 账号来自配置 app.auth.accounts（格式 username:sha256(password):ROLE，逗号分隔）；
 * - 口令以 SHA-256 摘要比对，明文不入库；
 * - 无配置时拒绝所有登录（失败显式，不提供默认弱口令）。
 *
 * 配置示例（来自环境变量 AUTH_ACCOUNTS，禁止硬编码真实口令）：
 *   sysadmin:<sha256>:SYSTEM_ADMIN,teacher01:<sha256>:TEACHER
 */
public class ConfigurableUserDirectory implements AuthService.UserDirectory {

    private final Map<String, Account> accounts = new HashMap<>();

    public ConfigurableUserDirectory(String accountsConfig) {
        if (accountsConfig == null || accountsConfig.trim().isEmpty()) return;
        for (String item : accountsConfig.split(",")) {
            String[] parts = item.trim().split(":");
            if (parts.length != 3) continue;
            String username = parts[0].trim();
            String pwdHash = parts[1].trim();
            Role role;
            try { role = Role.parse(parts[2]); }
            catch (IllegalArgumentException e) { continue; }
            if (!username.isEmpty() && !pwdHash.isEmpty()) {
                accounts.put(username, new Account(pwdHash, role));
            }
        }
    }

    @Override
    public boolean verify(String username, String password) {
        Account a = accounts.get(username);
        return a != null && constantTimeEquals(a.passwordHash, sha256(password == null ? "" : password));
    }

    @Override
    public Role roleOf(String username) {
        Account a = accounts.get(username);
        return a == null ? null : a.role;
    }

    /** 账号清单（脱敏）：只返回用户名与角色，不返回口令摘要。 */
    @Override
    public java.util.List<AuthService.AccountView> listAccounts() {
        java.util.List<AuthService.AccountView> out = new java.util.ArrayList<AuthService.AccountView>();
        java.util.List<String> names = new java.util.ArrayList<String>(accounts.keySet());
        java.util.Collections.sort(names);
        for (String name : names) {
            Account a = accounts.get(name);
            out.add(new AuthService.AccountView(name, a.role, "ENABLED"));
        }
        return out;
    }

    /** 供冒烟/联调生成摘要：echo -n 口令 | sha256sum。 */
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

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) diff |= a.charAt(i) ^ b.charAt(i);
        return diff == 0;
    }

    private static class Account {
        final String passwordHash;
        final Role role;
        Account(String passwordHash, Role role) {
            this.passwordHash = passwordHash;
            this.role = role;
        }
    }
}
