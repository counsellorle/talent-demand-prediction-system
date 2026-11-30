-- M1 / T-010：课程与调整域 - 课程资源三表（course / knowledge_point / project_case）
-- 依据 db-design.md 5.4.1~5.4.3 设计，schema 事实来源为该文档，禁止手工改库（ADR-10）。
-- 不建物理外键：关联靠索引字段 + 应用层校验（与 V2 一致）。
-- 说明：课程与知识库在 spec 术语表标【原文】无溯源要求，故按【待确认】留空处理，不强制溯源三字段。
-- course_update / adjustment 归 V7（M4），本脚本不建。

-- 1. course 课程体系【spec 术语：课程与知识库】【REQ-12】【INV-05】【AC-17】
CREATE TABLE IF NOT EXISTS course (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    course_name  VARCHAR(255) NOT NULL COMMENT '课程名称',
    course_type  VARCHAR(64)           COMMENT '课程类别',
    description  TEXT                  COMMENT '课程描述',
    status       VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / ARCHIVED',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程体系【INV-05 至少1套】';

-- 2. knowledge_point 知识技能点【REQ-13】【AC-18】
CREATE TABLE IF NOT EXISTS knowledge_point (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    point_name      VARCHAR(255) NOT NULL COMMENT '技能点名称（与术语表一致）',
    course_id       BIGINT       NOT NULL COMMENT '关联 course.id',
    tag_id          BIGINT                COMMENT '关联 skill_tag.id（映射技能，缺失时显式标记，AC-18）',
    mapping_status  VARCHAR(32)  NOT NULL DEFAULT 'MAPPED' COMMENT 'MAPPED / UNMAPPED（不以空映射冒充已关联）',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_course_id (course_id),
    KEY idx_tag_id (tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识技能点【AC-18 映射缺失显式标记】';

-- 3. project_case 项目案例【REQ-14】【AC-19】
CREATE TABLE IF NOT EXISTS project_case (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    case_name     VARCHAR(255) NOT NULL COMMENT '案例名称',
    phase         VARCHAR(64)  NOT NULL COMMENT '覆盖的软件工程环节（需求/设计/编码/测试/部署/运维）',
    description   TEXT                  COMMENT '案例描述',
    resource_url  VARCHAR(512)          COMMENT '资源地址',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_phase (phase)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目案例【AC-19 覆盖软件工程全环节】';
