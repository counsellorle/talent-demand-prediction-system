package com.njivt.talent.auth;

import java.util.Date;
import java.util.List;

/**
 * 账号维护能力（系统管理员专用，M9）。
 *
 * <p>读取侧仍走 {@link AuthService.UserDirectory}（登录、刷新、拉角色），
 * 这里只补充"增删改"这类管理动作，便于 JDBC（生产）与内存（联调/测试）两套实现共用同一个控制器。</p>
 *
 * <p>三员分立：只有 SYSTEM_ADMIN 持有 USER_MANAGE 权限，控制器在入口处统一校验；
 * 实现类只负责数据与一致性守卫（唯一性、最后一个系统管理员保护等）。</p>
 */
public interface AccountAdmin {

    /** 账号列表（不含口令摘要）。 */
    List<AccountRecord> list();

    /** 新建账号；用户名重复、口令不合规、角色非法均显式抛 E400。 */
    AccountRecord create(String username, String password, String role, String remark);

    /**
     * 修改账号：传 null 表示不改该字段。
     *
     * @param actor 操作人账号（来自令牌 sub），用于"不能停用/降级自己"的守卫
     */
    AccountRecord update(Long id, String role, String status, String password, String remark, String actor);

    /** 删除账号；不能删自己，也不能删掉最后一个可用的系统管理员。 */
    void delete(Long id, String actor);

    /** 记录一次成功登录（仅圆Jdbc实现落库，内存实现忽略）。 */
    default void touchLogin(String username) {
    }

    /** 账号视图：管理页面用，永不含口令或摘要。 */
    final class AccountRecord {
        private final Long id;
        private final String username;
        private final String role;
        private final String roleLabel;
        private final String status;
        private final String source;
        private final String remark;
        private final Date lastLoginAt;
        private final Date createdAt;

        public AccountRecord(Long id, String username, String role, String roleLabel, String status,
                             String source, String remark, Date lastLoginAt, Date createdAt) {
            this.id = id;
            this.username = username;
            this.role = role;
            this.roleLabel = roleLabel;
            this.status = status;
            this.source = source;
            this.remark = remark;
            this.lastLoginAt = lastLoginAt;
            this.createdAt = createdAt;
        }

        public Long getId() { return id; }
        public String getUsername() { return username; }
        public String getRole() { return role; }
        public String getRoleLabel() { return roleLabel; }
        public String getStatus() { return status; }
        public String getSource() { return source; }
        public String getRemark() { return remark; }
        public Date getLastLoginAt() { return lastLoginAt; }
        public Date getCreatedAt() { return createdAt; }
    }
}
