-- M1 / T-009~T-012：数据汇聚与治理域 + 标签库（共 9 张表）
-- 依据 db-design.md 5.1 / 5.2.1 设计，schema 事实来源为该文档，禁止手工改库（ADR-10）。
-- INV-01 落地：enterprise / position / recruitment_demand / skill / skill_tag 强制溯源三字段 NOT NULL。
-- 不建物理外键：关联靠索引字段 + 应用层校验（与 V2 一致）。
-- 字符集 utf8mb4 / 引擎 InnoDB。

-- 1. data_source 数据源配置【REQ-02】【INV-09】
CREATE TABLE IF NOT EXISTS data_source (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    source_name   VARCHAR(128) NOT NULL COMMENT '数据源名称',
    source_type   VARCHAR(32)  NOT NULL COMMENT '公开渠道/招聘平台公开信息/行业资料/统计公开数据/采购人提供资料',
    source_url    VARCHAR(512)          COMMENT '数据源地址',
    legal_basis   VARCHAR(512) NOT NULL COMMENT '合法性与合规使用说明（AC-03）',
    enabled       TINYINT      NOT NULL DEFAULT 1 COMMENT '是否启用',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_source_type (source_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据源配置（合法公开数据源）';

-- 2. collection_task 采集任务【REQ-02/20】【AC-03/04】
CREATE TABLE IF NOT EXISTS collection_task (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    task_name    VARCHAR(128) NOT NULL COMMENT '任务名称',
    source_id    BIGINT       NOT NULL COMMENT '关联 data_source.id',
    mode         VARCHAR(32)  NOT NULL COMMENT 'SCHEDULED / INCREMENTAL / MANUAL',
    cron_expr    VARCHAR(64)           COMMENT '定时表达式（mode=SCHEDULED 时必填）',
    status       VARCHAR(32)  NOT NULL DEFAULT 'IDLE' COMMENT 'IDLE / RUNNING / PAUSED',
    last_run_at  DATETIME              COMMENT '最近执行时间',
    created_by   BIGINT       NOT NULL COMMENT '创建人（sys_user.id，M6 建表）',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_source_id (source_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='采集任务配置';

-- 3. enterprise 企业库【spec 术语】【REQ-01】【AC-01/02】【INV-01】
CREATE TABLE IF NOT EXISTS enterprise (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    enterprise_name  VARCHAR(255) NOT NULL COMMENT '企业名称',
    region_province  VARCHAR(64)           COMMENT '省',
    region_city      VARCHAR(64)           COMMENT '市',
    industry         VARCHAR(128)          COMMENT '行业',
    source_channel   VARCHAR(128) NOT NULL COMMENT '来源渠道（INV-01）',
    collected_at     DATETIME     NOT NULL COMMENT '采集时间（INV-01）',
    source_ref       VARCHAR(512) NOT NULL COMMENT '原始链接或出处（INV-01）',
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_region (region_province, region_city),
    KEY idx_enterprise_name (enterprise_name),
    KEY idx_collected_at (collected_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='企业库【INV-01 溯源三字段】';

-- 4. position 岗位库【spec 术语】【REQ-01】【AC-01/02】【INV-01】
CREATE TABLE IF NOT EXISTS position (
    id                      BIGINT       NOT NULL AUTO_INCREMENT,
    position_name           VARCHAR(255) NOT NULL COMMENT '岗位名称',
    engineering_competence  TEXT                  COMMENT '工程能力要求（spec 术语）',
    region                  VARCHAR(128)          COMMENT '区域',
    source_channel          VARCHAR(128) NOT NULL COMMENT '来源渠道（INV-01）',
    collected_at            DATETIME     NOT NULL COMMENT '采集时间（INV-01）',
    source_ref              VARCHAR(512) NOT NULL COMMENT '原始链接或出处（INV-01）',
    created_at              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_position_name (position_name),
    KEY idx_region (region),
    KEY idx_collected_at (collected_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='岗位库【INV-01 溯源三字段】';

-- 5. recruitment_demand 招聘需求库【spec 术语】【REQ-01】【AC-01/02】【INV-01】
CREATE TABLE IF NOT EXISTS recruitment_demand (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    position_id     BIGINT       NOT NULL COMMENT '关联 position.id',
    education       VARCHAR(64)           COMMENT '学历要求',
    experience      VARCHAR(64)           COMMENT '经验要求',
    salary_min      DECIMAL(12,2)         COMMENT '薪资下限',
    salary_max      DECIMAL(12,2)         COMMENT '薪资上限',
    headcount       INT                   COMMENT '招聘人数',
    demand_date     DATE                  COMMENT '需求时间',
    source_channel  VARCHAR(128) NOT NULL COMMENT '来源渠道（INV-01）',
    collected_at    DATETIME     NOT NULL COMMENT '采集时间（INV-01）',
    source_ref      VARCHAR(512) NOT NULL COMMENT '原始链接或出处（INV-01）',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_position_id (position_id),
    KEY idx_demand_date (demand_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='招聘需求库【INV-01 溯源三字段】';

-- 6. skill 技能库【spec 术语】【REQ-01】【AC-01/02】【INV-01】
CREATE TABLE IF NOT EXISTS skill (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    position_id        BIGINT       NOT NULL COMMENT '关联 position.id',
    skill_requirement  VARCHAR(255)          COMMENT '技能要求（spec 术语）',
    tool_requirement   VARCHAR(255)          COMMENT '工具要求（spec 术语）',
    source_channel     VARCHAR(128) NOT NULL COMMENT '来源渠道（INV-01）',
    collected_at       DATETIME     NOT NULL COMMENT '采集时间（INV-01）',
    source_ref         VARCHAR(512) NOT NULL COMMENT '原始链接或出处（INV-01）',
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_position_id (position_id),
    KEY idx_skill_requirement (skill_requirement)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='技能库【INV-01 溯源三字段】';

-- 7. data_quality 数据质量评分【spec 术语】【REQ-04】【AC-06】
CREATE TABLE IF NOT EXISTS data_quality (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    biz_type    VARCHAR(64)  NOT NULL COMMENT '被评估对象类型（enterprise/position/...）',
    biz_id      BIGINT       NOT NULL COMMENT '被评估对象 ID',
    score       DECIMAL(5,2) NOT NULL COMMENT '质量评分',
    issues      JSON                  COMMENT '检测到的问题列表',
    checked_at  DATETIME     NOT NULL COMMENT '检测时间',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_biz (biz_type, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据质量评分【INV-02 质量门禁】';

-- 8. processing_ledger 处理台账【spec 术语】【REQ-04】【AC-06/07】
CREATE TABLE IF NOT EXISTS processing_ledger (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    biz_type      VARCHAR(64)  NOT NULL COMMENT '处理对象类型',
    biz_id        BIGINT       NOT NULL COMMENT '处理对象 ID',
    action        VARCHAR(64)  NOT NULL COMMENT '处理动作（去重/清洗/标记异常等）',
    detail        TEXT                  COMMENT '处理明细',
    operator      VARCHAR(64)           COMMENT '操作者（系统或用户）',
    processed_at  DATETIME     NOT NULL COMMENT '处理时间',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_biz (biz_type, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='处理台账【INV-02 质量门禁】';

-- 9. skill_tag 标签库【spec 术语：技能标签/标签库】【REQ-06】【AC-09/10】【INV-01】
CREATE TABLE IF NOT EXISTS skill_tag (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    tag_name            VARCHAR(255) NOT NULL COMMENT '标签名（须与术语表一致）',
    tag_type            VARCHAR(32)  NOT NULL COMMENT 'SKILL / TOOL / ENGINEERING',
    source_position_id  BIGINT                COMMENT '来源岗位（position.id）',
    raw_text            TEXT                  COMMENT '抽取原文片段',
    confidence          DECIMAL(5,4)          COMMENT '抽取置信度',
    status              VARCHAR(32)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / CONFIRMED / CORRECTED（无对应标签为 PENDING，不自动归并，AC-10）',
    corrected_by        BIGINT                COMMENT '校正人',
    source_channel      VARCHAR(128) NOT NULL COMMENT '来源渠道（INV-01）',
    collected_at        DATETIME     NOT NULL COMMENT '采集时间（INV-01）',
    source_ref          VARCHAR(512) NOT NULL COMMENT '原始链接或出处（INV-01）',
    created_at          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_tag_name (tag_name),
    KEY idx_tag_type (tag_type),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='标签库【INV-01 溯源三字段】';
