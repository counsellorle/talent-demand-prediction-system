-- M6 安全域【REQ-17/18】【AC-23/24/25/30/31】【INV-06/07/08】【C-08/09】
-- 三员分立、双人复核、审计日志的持久化表。
-- 说明：口令仅存 SHA-256 摘要（明文不入库）；刷新令牌存 Redis（不在此表）；
--       审计日志只写不改不删，审计员仅只读。
CREATE TABLE IF NOT EXISTS sys_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username      VARCHAR(64)  NOT NULL COMMENT '登录名',
    password_hash VARCHAR(128) NOT NULL COMMENT '口令 SHA-256 摘要（明文不入库）',
    real_name     VARCHAR(64)  DEFAULT NULL COMMENT '姓名',
    role          VARCHAR(32)  NOT NULL COMMENT '角色：SYSTEM_ADMIN/SECURITY_ADMIN/AUDITOR/PROFESSIONAL_LEAD/TEACHER/DATA_ANALYST',
    status        VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / DISABLED',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_role (role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户（三员分立的主体，口令摘要不落明文）';

CREATE TABLE IF NOT EXISTS sys_role (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    role_code     VARCHAR(32)  NOT NULL COMMENT '角色编码',
    role_name     VARCHAR(64)  NOT NULL COMMENT '角色名称',
    permissions   JSON         NOT NULL COMMENT '功能权限集合（RBAC，见 RbacPolicy）',
    data_scope    VARCHAR(64)  NOT NULL COMMENT '数据范围（DataScope）',
    description   VARCHAR(255) DEFAULT NULL COMMENT '职责说明',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统角色（角色-功能-数据三维权限配置）';

CREATE TABLE IF NOT EXISTS audit_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    actor         VARCHAR(64)  DEFAULT NULL COMMENT '操作人（登录用户）',
    operation     VARCHAR(64)  NOT NULL COMMENT '操作类型（含 AUTH_LOGIN/AUTH_REFRESH 登录审计）',
    detail        TEXT         DEFAULT NULL COMMENT '操作详情（敏感字段已脱敏）',
    result        VARCHAR(16)  NOT NULL DEFAULT 'success' COMMENT 'success / failure',
    trace_id      VARCHAR(64)  DEFAULT NULL COMMENT '链路追踪ID',
    timestamp     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_operation (operation),
    KEY idx_actor (actor),
    KEY idx_timestamp (timestamp)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审计日志（只写不改不删，审计员只读）';

CREATE TABLE IF NOT EXISTS sensitive_review (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    operation     VARCHAR(64)  NOT NULL COMMENT '敏感操作标识（sensitive_operations）',
    applicant     VARCHAR(64)  NOT NULL COMMENT '申请人',
    reviewer      VARCHAR(64)  NOT NULL COMMENT '复核人（须与申请人不同）',
    decision      VARCHAR(16)  NOT NULL DEFAULT 'APPROVED' COMMENT 'APPROVED / REJECTED',
    reason        VARCHAR(255) DEFAULT NULL COMMENT '说明（INV-06 越权拒绝原因等）',
    reviewed_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '复核时间',
    PRIMARY KEY (id),
    KEY idx_operation (operation)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='关键操作双人复核记录（AC-23/24）';
