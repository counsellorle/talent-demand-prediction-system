-- =====================================================================
-- V13：账号可维护 + 大模型可配置 + Token 用量可统计
--   1) sys_account：系统管理员可增删改账号与角色。此前账号只来自环境变量
--      AUTH_ACCOUNTS（口令 SHA-256），运维只能改 .env 重启，页面无法维护。
--      这里把账号落到库里，env 账号在启动时作为初始种子导入（source=ENV）。
--   2) ai_provider：大模型网关可自定义（地址/密钥/模型/温度/超时/默认供应商），
--      页面配置优先于环境变量，便于演示环境切换厂商而不必重建容器。
--   3) ai_usage：每次调用记录 prompt/completion/total token 与耗时，
--      用于回答"用了多少 token"，用量全部来自网关响应，不做估算。
-- =====================================================================

CREATE TABLE IF NOT EXISTS sys_account (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username      VARCHAR(64)  NOT NULL COMMENT '账号',
    password_hash CHAR(64)     NOT NULL COMMENT '口令 SHA-256 摘要（不存明文）',
    role          VARCHAR(32)  NOT NULL COMMENT '角色编码（RBAC）',
    status        VARCHAR(16)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED 启用 / DISABLED 停用',
    source        VARCHAR(16)  NOT NULL DEFAULT 'DB' COMMENT 'DB 页面创建 / ENV 环境变量种子',
    remark        VARCHAR(128) NULL COMMENT '备注',
    last_login_at DATETIME     NULL COMMENT '最近登录时间',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_account_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '系统账号（三员分立 + 业务角色）';

CREATE TABLE IF NOT EXISTS ai_provider (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    name          VARCHAR(64)  NOT NULL COMMENT '供应商配置名称（页面展示）',
    provider      VARCHAR(32)  NOT NULL DEFAULT 'OPENAI_COMPAT' COMMENT '协议类型，当前仅 OpenAI 兼容',
    base_url      VARCHAR(255) NOT NULL COMMENT '网关地址，如 https://api.xiaomimimo.com/v1',
    api_key       VARCHAR(255) NOT NULL COMMENT '调用密钥（接口返回时脱敏）',
    chat_model    VARCHAR(64)  NOT NULL COMMENT '对话模型',
    embed_model   VARCHAR(64)  NULL COMMENT '向量模型（可空）',
    auth_header   VARCHAR(64)  NOT NULL DEFAULT 'Authorization' COMMENT '鉴权头名',
    auth_prefix   VARCHAR(32)  NOT NULL DEFAULT 'Bearer ' COMMENT '鉴权值前缀，MiMo 为空串',
    temperature   DECIMAL(3, 2) NOT NULL DEFAULT 0.30 COMMENT '采样温度',
    max_tokens    INT          NOT NULL DEFAULT 800 COMMENT '单次最大输出 token',
    timeout_ms    INT          NOT NULL DEFAULT 30000 COMMENT '超时（毫秒）',
    max_retries   INT          NOT NULL DEFAULT 2 COMMENT '失败重试次数',
    is_default    TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否当前生效配置（全表至多一条为 1）',
    enabled       TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '启用状态',
    remark        VARCHAR(255) NULL COMMENT '备注',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_provider_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '大模型供应商配置';

CREATE TABLE IF NOT EXISTS ai_usage (
    id                BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    provider_name     VARCHAR(64) NULL COMMENT '供应商配置名（调用时快照）',
    model             VARCHAR(64) NULL COMMENT '实际调用的模型名',
    scene             VARCHAR(32) NULL COMMENT '业务场景：PREDICTION / TEST / EMBED / OTHER',
    prompt_tokens     INT         NOT NULL DEFAULT 0 COMMENT '输入 token（网关返回）',
    completion_tokens INT         NOT NULL DEFAULT 0 COMMENT '输出 token（网关返回）',
    total_tokens      INT         NOT NULL DEFAULT 0 COMMENT '合计 token（网关返回）',
    latency_ms        INT         NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
    success           TINYINT(1)  NOT NULL DEFAULT 1 COMMENT '调用是否成功',
    error_code        VARCHAR(32) NULL COMMENT '失败时的错误码',
    operator          VARCHAR(64) NULL COMMENT '触发人账号（令牌 sub）',
    created_at        DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_ai_usage_created (created_at),
    KEY idx_ai_usage_model (model)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '大模型调用与 token 用量台账';
