-- M4 / T-039~T-042：课程与调整域 - 更新建议与调整建议（course_update / adjustment）
-- 依据 db-design.md 5.4.4~5.4.5 设计，schema 事实来源为该文档，禁止手工改库（ADR-10）。
-- 不建物理外键：关联靠索引字段 + 应用层校验（与 V2/V4/V6 一致）。
-- 说明：课程与知识库在 spec 术语表标【原文】无溯源要求；adjustment 为业务输出，
--       来源链路通过建议内容中的依据引用承载（INV-11），本表按 db-design 建列。

-- 1. course_update 课程更新建议【REQ-14】【INV-10】
CREATE TABLE IF NOT EXISTS course_update (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    course_id    BIGINT       NOT NULL COMMENT '关联 course.id',
    proposer_id  BIGINT       NOT NULL COMMENT '提交教师（sys_user.id）',
    proposal     TEXT         NOT NULL COMMENT '更新建议内容',
    status       VARCHAR(32)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / REJECTED（未审批不生效，INV-10）',
    approver_id  BIGINT                COMMENT '审批人（专业负责人）',
    approved_at  DATETIME              COMMENT '审批时间',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_course_id (course_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程更新建议【INV-10 未审批不生效】';

-- 2. adjustment 专业调整建议【REQ-15】【INV-04】【AC-20/21】
CREATE TABLE IF NOT EXISTS adjustment (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    year          SMALLINT     NOT NULL COMMENT '年度',
    suggestion    TEXT         NOT NULL COMMENT '建议内容',
    project_list  JSON         NOT NULL COMMENT '配套项目清单',
    source_refs   JSON                  COMMENT '来源链路（INV-11：建议可追溯到数据来源与分析处理链路）',
    status        VARCHAR(32)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / CONFIRMED（专业负责人审阅确认）',
    confirmer_id  BIGINT                COMMENT '确认人',
    confirmed_at  DATETIME              COMMENT '确认时间',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_year (year),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='专业调整建议【INV-04 每年≥4项】';
